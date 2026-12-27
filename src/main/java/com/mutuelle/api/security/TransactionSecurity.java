package com.mutuelle.api.security;

import com.mutuelle.api.service.OtpService;
import com.mutuelle.api.service.ParametresGenerauxService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Exige ce que le niveau de sécurité de l'opération réclame (tâche T11).
 *
 * <p>Deux entrées. {@link SecurityLevelInterceptor} appelle {@link #require(SecurityLevel)} à
 * partir de l'annotation posée sur la méthode du contrôleur, avant même la lecture du corps de
 * la demande. Les services, eux, appellent {@link #requireSensitiveIfAbove(BigDecimal)} ou
 * {@link #requireSensitive()} quand c'est la <i>valeur</i> de l'opération qui la rend sensible
 * — un montant au-dessus du seuil réglé en assemblée, un changement d'adresse — ce que
 * l'annotation seule ne peut pas savoir. Dans les deux cas, l'exigence est tenue <b>avant</b>
 * l'enregistrement.</p>
 *
 * <p>Pourquoi ne pas tout faire dans l'intercepteur : il faudrait y lire le montant, donc le
 * corps de la demande, donc le mettre en mémoire tampon pour que le contrôleur puisse le lire
 * à son tour. Le service, lui, a déjà le montant sous les yeux, et connaît le montant
 * <i>effectif</i> — celui d'un remboursement, par exemple, n'est pas toujours celui que la
 * demande annonce.</p>
 */
@Component
public class TransactionSecurity {

    private static final Logger log = LoggerFactory.getLogger(TransactionSecurity.class);

    private final PinProof pinProof;
    private final OtpService otp;
    private final ParametresGenerauxService parametres;

    public TransactionSecurity(PinProof pinProof, OtpService otp, ParametresGenerauxService parametres) {
        this.pinProof = pinProof;
        this.otp = otp;
        this.parametres = parametres;
    }

    /** Tient l'exigence du niveau donné pour la demande en cours. */
    public void require(SecurityLevel level) {
        if (level == SecurityLevel.CONSULTATION) {
            return;
        }
        requeteCourante().ifPresent(request -> {
            pinProof.require(request);
            if (level.atLeast(SecurityLevel.SENSITIVE_OPERATION)) {
                otp.require(request);
            }
        });
    }

    /**
     * Élève l'opération en cours au niveau sensible : code secret <b>et</b> code reçu par
     * courriel. Appelée depuis un service, après que l'intercepteur a déjà tenu le niveau
     * déclaré ; seule la part qui manque est donc réellement exigée.
     */
    public void requireSensitive() {
        require(SecurityLevel.SENSITIVE_OPERATION);
    }

    /**
     * Élève l'opération au niveau sensible si son montant dépasse le seuil réglé en assemblée
     * ({@code seuil_operation_sensible} des paramètres généraux, 100 000 FCFA par défaut).
     *
     * <p>C'est la règle qui attrape ce que la liste des opérations ne prévoit pas : une épargne
     * de niveau courant devient sensible à 2 000 000 FCFA, parce que c'est la somme qui fait le
     * dégât, pas le nom de l'opération.</p>
     */
    public void requireSensitiveIfAbove(BigDecimal montant) {
        if (montant == null) {
            return;
        }
        parametres.seuilOperationSensible()
                // Un seuil à zéro ne s'applique pas : seul le niveau déclaré compte alors.
                .filter(seuil -> seuil.signum() > 0 && montant.compareTo(seuil) > 0)
                .ifPresent(seuil -> {
                    log.debug("[OPERATION] Montant {} au-dessus du seuil {} : confirmation exigee", montant, seuil);
                    requireSensitive();
                });
    }

    /** Consomme le code de confirmation une fois l'opération réellement enregistrée. */
    public void operationReussie() {
        requeteCourante().ifPresent(otp::operationReussie);
    }

    /**
     * La demande HTTP en cours, s'il y en a une. Vide quand le code tourne hors d'une demande —
     * les rappels d'échéance du planificateur, par exemple : il n'y a alors personne à qui
     * réclamer un code, et rien à exiger.
     */
    private static Optional<HttpServletRequest> requeteCourante() {
        return Optional.ofNullable(RequestContextHolder.getRequestAttributes())
                .filter(ServletRequestAttributes.class::isInstance)
                .map(ServletRequestAttributes.class::cast)
                .map(ServletRequestAttributes::getRequest);
    }
}
