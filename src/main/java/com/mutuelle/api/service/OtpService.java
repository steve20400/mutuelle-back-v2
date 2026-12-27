package com.mutuelle.api.service;

import com.mutuelle.api.config.OtpProperties;
import com.mutuelle.api.entity.CodeUsageUnique;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.PasswordAccount;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Code reçu par courriel avant une opération sensible (tâche T11).
 *
 * <p>Réponse à la question posée en évaluation : « à quoi sert le courriel si l'argent est déjà
 * parti ? ». Ici il sert <b>avant</b> : le code est contrôlé pendant que la demande traverse la
 * chaîne, et l'opération n'atteint pas le code métier sans lui. Le code secret (tâche T5) est
 * dans la tête de la personne ; ce code-ci est dans une autre boîte. Un téléphone volé donne
 * l'un, rarement les deux.</p>
 *
 * <p><b>Le code n'est consommé qu'une fois l'opération réussie.</b> Le consommer dès la
 * vérification obligerait à en demander un nouveau chaque fois qu'une règle métier refuse la
 * demande — un montant hors des bornes, une caisse insuffisante — alors que le code n'y est
 * pour rien.</p>
 *
 * <p><b>Les comptes sans adresse confirmée en sont dispensés.</b> 42 des 61 membres sont dans
 * ce cas (tâche T9) : exiger d'eux un code qu'ils ne peuvent pas recevoir reviendrait à leur
 * interdire tout retrait, tout prêt et toute aide. La protection s'allume donc compte par
 * compte, à mesure que les adresses se confirment — comme celle du code secret s'allume à
 * mesure que les membres choisissent leur code.</p>
 */
@Service
// Un refus est une issue normale : sans cela, le compteur d'essais du code serait annulé en
// même temps que l'exception remonterait. Même piège qu'aux tâches T4, T7, T9 et T10.
@Transactional(noRollbackFor = BusinessException.class)
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    /** En-tête qui porte le code reçu par courriel. */
    public static final String OTP_HEADER = "X-Otp-Code";

    /** Demandes de code tolérées par heure et par compte. */
    public static final int MAX_DEMANDES_PAR_HEURE = 3;

    /** Marque posée sur la demande en cours : le code est bon, il reste à le consommer. */
    private static final String A_CONSOMMER = OtpService.class.getName() + ".aConsommer";

    private final OneTimeCodeService codes;
    private final AccountLookup comptes;
    private final MailService mails;
    private final OtpProperties properties;

    public OtpService(OneTimeCodeService codes, AccountLookup comptes, MailService mails,
                      OtpProperties properties) {
        this.codes = codes;
        this.comptes = comptes;
        this.mails = mails;
        this.properties = properties;
    }

    /** Engendre un code et l'envoie à l'adresse du compte connecté. */
    public void envoyerLeCode() {
        PasswordAccount compte = comptes.courant();
        Membre titulaire = compte.titulaireJoignable()
                .orElseThrow(() -> new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED));

        String code = codes.emettre(compte.getTypeCompte(), compte.getId(),
                        CodeUsageUnique.Usage.OPERATION_SENSIBLE, MAX_DEMANDES_PAR_HEURE)
                .orElseThrow(() -> new BusinessException(ErrorCode.TOO_MANY_CODE_REQUESTS,
                        "minutes", OneTimeCodeService.FENETRE_QUOTA.toMinutes()));

        if (!MailTextes.codeDOperation(mails, titulaire, code)) {
            log.warn("[OPERATION] Code d'operation non parti vers le compte {}", compte.getId());
        }
    }

    /**
     * Refuse la demande si le code reçu par courriel manque ou ne convient pas.
     *
     * @throws BusinessException {@link ErrorCode#OTP_REQUIRED} (401) sans code,
     *         {@link ErrorCode#CODE_INVALID} (400) sur un code faux, avec les essais restants
     */
    public void require(HttpServletRequest request) {
        if (!properties.required()) {
            return;
        }
        PasswordAccount compte = comptes.courant();
        if (compte.titulaireJoignable().isEmpty()) {
            log.debug("[OPERATION] Compte {} sans adresse confirmee : code non exige", compte.getId());
            return;
        }
        String code = request.getHeader(OTP_HEADER);
        if (code == null || code.isBlank()) {
            log.debug("[OPERATION] {} refusee sur {} : aucun code de confirmation",
                    request.getMethod(), request.getRequestURI());
            throw new BusinessException(ErrorCode.OTP_REQUIRED);
        }
        codes.verifier(compte.getTypeCompte(), compte.getId(),
                CodeUsageUnique.Usage.OPERATION_SENSIBLE, code.trim());
        request.setAttribute(A_CONSOMMER, compte);
    }

    /**
     * Consomme le code une fois l'opération réellement enregistrée. Sans effet si aucun code
     * n'a été vérifié pour cette demande.
     */
    public void operationReussie(HttpServletRequest request) {
        Object compte = request.getAttribute(A_CONSOMMER);
        if (compte instanceof PasswordAccount titulaire) {
            request.removeAttribute(A_CONSOMMER);
            codes.supprimer(titulaire.getTypeCompte(), titulaire.getId(),
                    CodeUsageUnique.Usage.OPERATION_SENSIBLE);
        }
    }
}
