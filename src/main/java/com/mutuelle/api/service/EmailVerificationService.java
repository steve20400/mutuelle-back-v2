package com.mutuelle.api.service;

import com.mutuelle.api.entity.ActionSecurite;
import com.mutuelle.api.entity.CodeUsageUnique;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.security.CurrentAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Vérification de l'adresse courriel d'un membre (tâche T9).
 *
 * <p>Pourquoi vérifier : sur les 61 vrais membres, <b>42 ont une adresse fictive</b> en
 * {@code @mutuelle.com}, saisie pour remplir le formulaire. Écrire à ces adresses ferait
 * rejeter nos envois et abîmerait la réputation du domaine. D'où la règle, tenue par le
 * reste de l'application : <b>tant qu'une adresse n'est pas vérifiée, rien d'autre que le
 * code n'y est envoyé</b>.</p>
 *
 * <p>Le code lui-même — six chiffres, dix minutes, cinq essais, conservé sous forme
 * d'empreinte — est l'affaire de {@link OneTimeCodeService}, partagé avec les deux parcours
 * du mot de passe (tâche T10).</p>
 */
@Service
// Un refus est une issue normale : voir le commentaire de OneTimeCodeService.
@Transactional(noRollbackFor = BusinessException.class)
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);

    private final MembreRepository membres;
    private final OneTimeCodeService codes;
    private final MailService mails;
    private final CurrentAccount currentAccount;
    private final AuditService journal;

    public EmailVerificationService(MembreRepository membres, OneTimeCodeService codes,
                                    MailService mails, CurrentAccount currentAccount,
                                    AuditService journal) {
        this.membres = membres;
        this.codes = codes;
        this.mails = mails;
        this.currentAccount = currentAccount;
        this.journal = journal;
    }

    /** Engendre un code, l'enregistre haché, et l'envoie à l'adresse du compte connecté. */
    public void envoyerLeCode() {
        Membre membre = membreCourant();
        if (Boolean.TRUE.equals(membre.getCourrielVerifie())) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_VERIFIED);
        }

        // Aucun quota ici : la route demande un jeton, et le membre ne peut demander un code
        // que pour sa propre adresse. Le quota de la tâche T10 protège le mot de passe oublié,
        // qui lui n'est pas authentifié.
        String code = codes.emettre(TypeCompte.MEMBRE, membre.getId(),
                CodeUsageUnique.Usage.VERIFICATION_COURRIEL, null)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR));

        if (!MailTextes.codeDeVerification(mails, membre, code)) {
            // Le code reste valable : il part peut-être par un autre moyen, et faire
            // échouer la demande n'aiderait personne.
            log.warn("[COURRIEL] Code de verification non parti vers {}", membre.getCouriel());
        }
    }

    /** Vérifie le code saisi et marque l'adresse comme vérifiée. */
    public void verifier(String code) {
        Membre membre = membreCourant();
        if (Boolean.TRUE.equals(membre.getCourrielVerifie())) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_VERIFIED);
        }
        codes.consommer(TypeCompte.MEMBRE, membre.getId(),
                CodeUsageUnique.Usage.VERIFICATION_COURRIEL, code);

        membre.setCourrielVerifie(true);
        membre.setDateVerificationCourriel(LocalDateTime.now());
        membres.save(membre);
        log.info("[COURRIEL] Adresse verifiee pour le membre {}", membre.getId());
        // Journal de securite, visible du seul titulaire (tache T13).
        journal.recordSecurity(TypeCompte.MEMBRE, membre.getId(), ActionSecurite.COURRIEL_CONFIRME);
    }

    private Membre membreCourant() {
        return currentAccount.memberId()
                .flatMap(membres::findById)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }
}
