package com.mutuelle.api.service;

import com.mutuelle.api.entity.CodeUsageUnique;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.CodeUsageUniqueRepository;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.security.CurrentAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Vérification de l'adresse courriel d'un membre (tâche T9).
 *
 * <p>Pourquoi vérifier : sur les 61 vrais membres, <b>42 ont une adresse fictive</b> en
 * {@code @mutuelle.com}, saisie pour remplir le formulaire. Écrire à ces adresses ferait
 * rejeter nos envois et abîmerait la réputation du domaine. D'où la règle, tenue par le
 * reste de l'application : <b>tant qu'une adresse n'est pas vérifiée, rien d'autre que le
 * code n'y est envoyé</b>.</p>
 *
 * <p>Le code fait six chiffres, vaut dix minutes, et n'est conservé que sous forme
 * d'empreinte. Cinq essais au plus : au-delà, il faut en demander un nouveau, ce qui évite
 * qu'on essaie le million de combinaisons.</p>
 */
@Service
// Un refus est une issue normale : sans cela, le compteur d'essais serait annulé en même
// temps que l'exception remonterait, et les cinq essais ne seraient jamais atteints. Même
// piège qu'aux tâches T4 et T7.
@Transactional(noRollbackFor = BusinessException.class)
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);

    public static final Duration VALIDITE = Duration.ofMinutes(10);
    public static final int MAX_ESSAIS = 5;

    private static final SecureRandom ALEA = new SecureRandom();

    private final MembreRepository membres;
    private final CodeUsageUniqueRepository codes;
    private final PasswordService passwords;
    private final MailService mails;
    private final CurrentAccount currentAccount;

    public EmailVerificationService(MembreRepository membres, CodeUsageUniqueRepository codes,
                                    PasswordService passwords, MailService mails,
                                    CurrentAccount currentAccount) {
        this.membres = membres;
        this.codes = codes;
        this.passwords = passwords;
        this.mails = mails;
        this.currentAccount = currentAccount;
    }

    /** Engendre un code, l'enregistre haché, et l'envoie à l'adresse du compte connecté. */
    public void envoyerLeCode() {
        Membre membre = membreCourant();
        if (Boolean.TRUE.equals(membre.getCourrielVerifie())) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_VERIFIED);
        }

        String code = String.format("%06d", ALEA.nextInt(1_000_000));
        CodeUsageUnique enregistre = codes
                .findByTypeCompteAndCompteIdAndUsagePrevu(TypeCompte.MEMBRE, membre.getId(),
                        CodeUsageUnique.Usage.VERIFICATION_COURRIEL)
                .orElseGet(() -> CodeUsageUnique.builder()
                        .typeCompte(TypeCompte.MEMBRE)
                        .compteId(membre.getId())
                        .usagePrevu(CodeUsageUnique.Usage.VERIFICATION_COURRIEL)
                        .build());
        enregistre.setEmpreinte(passwords.encode(code));
        enregistre.setDateFin(LocalDateTime.now().plus(VALIDITE));
        enregistre.setEssais(0);
        codes.save(enregistre);

        Map<String, Object> valeurs = Map.of(
                "prenom", prenomDe(membre),
                "minutes", VALIDITE.toMinutes(),
                "code", code);
        boolean parti = mails.envoyer(membre.getCouriel(), membre.getLanguePreferee(),
                "code-verification", "mail.code.objet",
                Map.of("titre", "mail.code.titre",
                        "bonjour", "mail.code.bonjour",
                        "explication", "mail.code.explication",
                        "duree", "mail.code.duree",
                        "pasVous", "mail.code.pasVous",
                        "pied", "mail.pied"),
                valeurs);
        if (!parti) {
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
        CodeUsageUnique enregistre = codes
                .findByTypeCompteAndCompteIdAndUsagePrevu(TypeCompte.MEMBRE, membre.getId(),
                        CodeUsageUnique.Usage.VERIFICATION_COURRIEL)
                .orElseThrow(() -> new BusinessException(ErrorCode.CODE_NOT_REQUESTED));

        if (enregistre.getDateFin().isBefore(LocalDateTime.now())) {
            codes.delete(enregistre);
            throw new BusinessException(ErrorCode.CODE_EXPIRED);
        }
        if (enregistre.getEssais() >= MAX_ESSAIS) {
            codes.delete(enregistre);
            throw new BusinessException(ErrorCode.CODE_TOO_MANY_ATTEMPTS);
        }
        if (!passwords.matches(code, enregistre.getEmpreinte())) {
            enregistre.setEssais(enregistre.getEssais() + 1);
            codes.save(enregistre);
            throw new BusinessException(ErrorCode.CODE_INVALID,
                    "remaining", MAX_ESSAIS - enregistre.getEssais());
        }

        membre.setCourrielVerifie(true);
        membre.setDateVerificationCourriel(LocalDateTime.now());
        membres.save(membre);
        codes.delete(enregistre);
        log.info("[COURRIEL] Adresse verifiee pour le membre {}", membre.getId());
    }

    private Membre membreCourant() {
        return currentAccount.memberId()
                .flatMap(membres::findById)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    private static String prenomDe(Membre membre) {
        String prenom = membre.getPrenom();
        return prenom == null || prenom.isBlank() ? membre.getNom() : prenom;
    }
}
