package com.mutuelle.api.service;

import com.mutuelle.api.entity.ActionSecurite;
import com.mutuelle.api.entity.LockableAccount;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PosteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Verrouillage du compte après des mots de passe faux (tâche T7).
 *
 * <p>Rien n'empêchait d'essayer les mots de passe un par un : chaque tentative fausse
 * renvoyait « identifiant ou mot de passe incorrect », sans fin ni trace. Cinq échecs
 * consécutifs ferment désormais le compte un quart d'heure, et le compteur repart à zéro
 * dès qu'une connexion réussit — ce sont bien cinq échecs <i>de suite</i>.</p>
 *
 * <p>C'est la deuxième des trois mesures de la tâche : la limitation de débit
 * ({@code AuthRateLimitFilter}) arrête un script avant qu'il n'atteigne un compte, et la
 * vérification anti-robot protège l'écran de connexion. Le verrouillage, lui, protège un
 * compte précis, y compris contre des tentatives lentes et réparties qui passeraient sous
 * la limitation.</p>
 *
 * <p>Comme pour le code secret, l'heure réelle est utilisée, et non l'horloge simulée des
 * démonstrations : un réglage d'affichage ne doit pas lever une protection.</p>
 */
@Service
// Un refus est une issue normale ici : sans cela, Spring annulerait la transaction en même
// temps qu'il laisse passer l'exception, le compteur ne serait jamais écrit, et le
// verrouillage ne se déclencherait jamais. Même piège qu'à la tâche T4.
@Transactional(noRollbackFor = BusinessException.class)
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    /** Mots de passe faux tolérés avant verrouillage. */
    public static final int MAX_ATTEMPTS = 5;

    /** Durée du verrouillage une fois les tentatives épuisées. */
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final MembreRepository membreRepository;
    private final PosteRepository posteRepository;
    private final NotificationEvents evenements;
    private final AuditService journal;

    public LoginAttemptService(MembreRepository membreRepository, PosteRepository posteRepository,
                               NotificationEvents evenements, AuditService journal) {
        this.membreRepository = membreRepository;
        this.posteRepository = posteRepository;
        this.evenements = evenements;
        this.journal = journal;
    }

    /**
     * Refuse la connexion si le compte est verrouillé. Appelée avant toute comparaison de
     * mot de passe, pour qu'un compte bloqué le reste même avec le bon.
     */
    public void requireNotLocked(LockableAccount account) {
        LocalDateTime until = account.getLoginLockedUntil();
        if (until != null && until.isAfter(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED, "minutes", minutesUntil(until));
        }
    }

    /**
     * Enregistre un mot de passe faux. Au cinquième, le compte est verrouillé et le
     * compteur repart : le verrouillage suivant demandera de nouveau cinq tentatives.
     *
     * @return l'exception à lever, ou {@code null} tant que le compte n'est pas verrouillé
     *         — l'appelant renvoie alors son « identifiant ou mot de passe incorrect »
     *         habituel, qui ne dit pas si le compte existe.
     */
    public BusinessException recordFailure(LockableAccount account) {
        int attempts = (account.getFailedLoginAttempts() == null ? 0 : account.getFailedLoginAttempts()) + 1;
        if (attempts >= MAX_ATTEMPTS) {
            LocalDateTime until = LocalDateTime.now().plus(LOCK_DURATION);
            account.setFailedLoginAttempts(0);
            account.setLoginLockedUntil(until);
            save(account);
            // Le courriel d'alerte au titulaire est la tâche T9 : il n'y a pas encore
            // d'envoi de courriels. En attendant, la trace reste dans les journaux.
            log.warn("[CONNEXION] Compte {} ({}) verrouille jusqu'a {} apres {} mots de passe faux",
                    account.getId(), account.getLoginName(), until, MAX_ATTEMPTS);
            // Prevenir le titulaire : c'est peut-etre quelqu'un qui cherche son mot de passe.
            // Pour un poste du bureau, c'est le membre qui l'occupe qui porte le telephone.
            evenements.compteVerrouille(titulaire(account), minutesUntil(until));
            journal.recordSecurity(typeDe(account), account.getId(), ActionSecurite.COMPTE_VERROUILLE);
            return new BusinessException(ErrorCode.ACCOUNT_LOCKED, "minutes", minutesUntil(until));
        }
        account.setFailedLoginAttempts(attempts);
        save(account);
        log.info("[CONNEXION] Mot de passe faux sur {} ({} sur {})",
                account.getLoginName(), attempts, MAX_ATTEMPTS);
        // Journal de securite (tache T13) : c'est au titulaire de voir qu'on essaie son compte.
        journal.recordSecurity(typeDe(account), account.getId(), ActionSecurite.MOT_DE_PASSE_FAUX);
        return null;
    }

    /** Connexion réussie : le compteur et le verrou repartent de zéro. */
    public void recordSuccess(LockableAccount account) {
        if ((account.getFailedLoginAttempts() != null && account.getFailedLoginAttempts() > 0)
                || account.getLoginLockedUntil() != null) {
            account.setFailedLoginAttempts(0);
            account.setLoginLockedUntil(null);
            save(account);
        }
    }

    private static long minutesUntil(LocalDateTime until) {
        return Math.max(1, Duration.between(LocalDateTime.now(), until).toMinutes() + 1);
    }

    /** Sous quel type ranger ce compte au journal de securite. */
    private static TypeCompte typeDe(LockableAccount account) {
        return account instanceof Poste ? TypeCompte.POSTE : TypeCompte.MEMBRE;
    }

    /** La personne a prevenir : le membre lui-meme, ou celui qui occupe le poste. */
    private static Membre titulaire(LockableAccount account) {
        return account instanceof Poste poste ? poste.getMembre() : (Membre) account;
    }

    private void save(LockableAccount account) {
        if (account instanceof Poste poste) {
            posteRepository.save(poste);
        } else {
            membreRepository.save((Membre) account);
        }
    }
}
