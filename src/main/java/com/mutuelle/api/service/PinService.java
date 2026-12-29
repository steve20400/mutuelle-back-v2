package com.mutuelle.api.service;

import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.ActionSecurite;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.entity.PinHolder;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PosteRepository;
import com.mutuelle.api.security.CurrentAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Code secret du compte (tâche T4).
 *
 * <p>Avant cette tâche, le code était enregistré dans le téléphone sous une clé unique :
 * deux personnes qui se connectaient sur le même appareil partageaient le même code, et
 * la même personne devait en choisir un nouveau sur chaque téléphone. Le code appartient
 * désormais au <b>compte</b>, il est vérifié ici, et seule son empreinte BCrypt est
 * conservée — jamais le code lui-même.</p>
 *
 * <p>Un membre et un poste du bureau ont chacun le leur : tous deux sont des
 * {@link PinHolder}, et c'est le sujet du jeton qui désigne lequel est concerné.</p>
 *
 * <p>Le blocage après cinq essais s'appuie sur l'heure réelle, et non sur l'horloge
 * simulée des démonstrations : un réglage d'affichage ne doit pas pouvoir lever une
 * protection.</p>
 */
@Service
// noRollbackFor : un refus metier est une issue NORMALE ici, et le compteur d'essais
// doit survivre. Sans cela, Spring annulerait la transaction en meme temps qu'il laisse
// passer l'exception : l'essai rate ne serait jamais enregistre et les cinq essais ne
// seraient jamais atteints, donc le blocage ne se declencherait jamais.
@Transactional(noRollbackFor = BusinessException.class)
public class PinService {

    private static final Logger log = LoggerFactory.getLogger(PinService.class);

    /** Essais ratés tolérés avant blocage. */
    public static final int MAX_ATTEMPTS = 5;

    /** Durée du blocage une fois les essais épuisés. */
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final MembreRepository membreRepository;
    private final PosteRepository posteRepository;
    private final PasswordService passwordService;
    private final JwtService jwtService;
    private final CurrentAccount currentAccount;
    private final AuditService journal;

    public PinService(MembreRepository membreRepository, PosteRepository posteRepository,
                      PasswordService passwordService, JwtService jwtService,
                      CurrentAccount currentAccount, AuditService journal) {
        this.membreRepository = membreRepository;
        this.posteRepository = posteRepository;
        this.passwordService = passwordService;
        this.jwtService = jwtService;
        this.currentAccount = currentAccount;
        this.journal = journal;
    }

    /** Le compte a-t-il déjà choisi un code ? */
    @Transactional(readOnly = true, noRollbackFor = BusinessException.class)
    public boolean hasPin() {
        return currentHolder().getPinHash() != null;
    }

    /** Premier choix du code. Un compte qui en a déjà un doit passer par le changement. */
    public void create(String pin) {
        PinHolder holder = currentHolder();
        if (holder.getPinHash() != null) {
            throw new BusinessException(ErrorCode.PIN_ALREADY_SET);
        }
        holder.setPinHash(passwordService.encode(pin));
        resetAttempts(holder);
        save(holder);
        log.info("[CODE SECRET] Code choisi pour le compte {}", holder.getId());
        // Journal de securite, visible du seul titulaire (tache T13). Le code lui-meme n'y
        // figure evidemment pas : le journal dit qu'un code a ete choisi, jamais lequel.
        journal.recordSecurity(typeDe(holder), holder.getId(), ActionSecurite.CODE_SECRET_CHOISI);
    }

    /**
     * Vérifie le code et délivre un jeton court qui prouve cette vérification.
     * Cinq échecs consécutifs bloquent le compte un quart d'heure.
     */
    public String verify(String pin) {
        PinHolder holder = currentHolder();
        requireNotLocked(holder);
        if (holder.getPinHash() == null) {
            throw new BusinessException(ErrorCode.PIN_NOT_SET);
        }
        if (!passwordService.matches(pin, holder.getPinHash())) {
            throw registerFailure(holder);
        }
        resetAttempts(holder);
        save(holder);
        return jwtService.issuePinToken(holder.getId(), currentAccount.memberId().orElse(null));
    }

    /** Changement du code : l'ancien est exigé, et un ancien faux compte comme un essai raté. */
    public void change(String currentPin, String newPin) {
        PinHolder holder = currentHolder();
        requireNotLocked(holder);
        if (holder.getPinHash() == null) {
            throw new BusinessException(ErrorCode.PIN_NOT_SET);
        }
        if (!passwordService.matches(currentPin, holder.getPinHash())) {
            throw registerFailure(holder);
        }
        holder.setPinHash(passwordService.encode(newPin));
        resetAttempts(holder);
        save(holder);
        log.info("[CODE SECRET] Code modifié pour le compte {}", holder.getId());
        journal.recordSecurity(typeDe(holder), holder.getId(), ActionSecurite.CODE_SECRET_CHANGE);
    }

    /**
     * Code oublié : le mot de passe du compte remplace l'ancien code. C'est aussi la
     * seule façon de sortir d'un blocage avant la fin des quinze minutes, ce qui est
     * voulu — la personne prouve autrement qui elle est.
     */
    public void reset(String password, String newPin) {
        PinHolder holder = currentHolder();
        if (!passwordService.matches(password, passwordOf(holder))) {
            throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        holder.setPinHash(passwordService.encode(newPin));
        resetAttempts(holder);
        save(holder);
        log.info("[CODE SECRET] Code réinitialisé par mot de passe pour le compte {}", holder.getId());
    }

    // -------------------------------------------------------------------------

    private void requireNotLocked(PinHolder holder) {
        LocalDateTime until = holder.getPinLockedUntil();
        if (until != null && until.isAfter(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.PIN_LOCKED, "minutes", minutesUntil(until));
        }
    }

    /**
     * Enregistre un essai raté et renvoie l'exception à lever. Au cinquième, le compte
     * est bloqué et le compteur repart : le blocage suivant demandera de nouveau cinq
     * essais, il ne s'enchaîne pas à chaque tentative.
     */
    private BusinessException registerFailure(PinHolder holder) {
        journal.recordSecurity(typeDe(holder), holder.getId(), ActionSecurite.CODE_SECRET_FAUX);
        int attempts = (holder.getPinFailedAttempts() == null ? 0 : holder.getPinFailedAttempts()) + 1;
        if (attempts >= MAX_ATTEMPTS) {
            LocalDateTime until = LocalDateTime.now().plus(LOCK_DURATION);
            holder.setPinFailedAttempts(0);
            holder.setPinLockedUntil(until);
            save(holder);
            log.warn("[CODE SECRET] Compte {} bloqué jusqu'à {} après {} essais", holder.getId(), until, MAX_ATTEMPTS);
            return new BusinessException(ErrorCode.PIN_LOCKED, "minutes", minutesUntil(until));
        }
        holder.setPinFailedAttempts(attempts);
        save(holder);
        return new BusinessException(ErrorCode.PIN_INVALID, "remaining", MAX_ATTEMPTS - attempts);
    }

    private static long minutesUntil(LocalDateTime until) {
        long minutes = Duration.between(LocalDateTime.now(), until).toMinutes();
        return Math.max(1, minutes + 1);
    }

    private static void resetAttempts(PinHolder holder) {
        holder.setPinFailedAttempts(0);
        holder.setPinLockedUntil(null);
    }

    /** Le compte désigné par le jeton de la demande : un membre, ou un poste du bureau. */
    private PinHolder currentHolder() {
        String subject = currentAccount.subject()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        if (currentAccount.isBoard()) {
            return posteRepository.findById(subject)
                    .orElseThrow(() -> new BusinessException(ErrorCode.POSITION_NOT_FOUND));
        }
        return membreRepository.findById(subject)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    private static String passwordOf(PinHolder holder) {
        return holder instanceof Poste poste ? poste.getMotDePasse() : ((Membre) holder).getMotDePasse();
    }

    private void save(PinHolder holder) {
        if (holder instanceof Poste poste) {
            posteRepository.save(poste);
        } else {
            membreRepository.save((Membre) holder);
        }
    }

    /** Sous quel type ranger ce compte au journal de securite (tache T13). */
    private static TypeCompte typeDe(PinHolder holder) {
        return holder instanceof Poste ? TypeCompte.POSTE : TypeCompte.MEMBRE;
    }
}
