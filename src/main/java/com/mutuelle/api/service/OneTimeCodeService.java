package com.mutuelle.api.service;

import com.mutuelle.api.entity.CodeUsageUnique;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.CodeUsageUniqueRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Codes à six chiffres envoyés par courriel : émission, vérification, quota (tâches T9 et T10).
 *
 * <p>Trois parcours s'en servent — vérifier une adresse, changer son mot de passe en étant
 * connecté, retrouver un mot de passe oublié — avec exactement les mêmes règles : dix minutes
 * de validité, cinq essais, un seul code valable à la fois par compte et par usage. Elles sont
 * écrites ici une fois, plutôt que recopiées dans chaque service.</p>
 *
 * <p>Le code n'est conservé que sous forme d'<b>empreinte</b> : un code en clair en base serait
 * lisible par qui accède à la base, et il suffit à prendre la main sur un compte. Sa valeur en
 * clair n'existe que le temps de partir dans le courriel.</p>
 *
 * <p><b>Le quota</b> compte les demandes, pas les essais. Il protège la boîte aux lettres du
 * titulaire : le mot de passe oublié ne demande aucune authentification, et sans quota, taper
 * l'adresse de quelqu'un en boucle lui enverrait autant de courriels. Les cinq essais, eux,
 * protègent le compte : ils empêchent d'essayer le million de combinaisons.</p>
 */
@Service
// Un refus est une issue normale : sans cela, Spring annulerait la transaction en même temps
// qu'il laisse passer l'exception, le compteur d'essais ne serait jamais écrit, et les cinq
// essais ne seraient jamais atteints. Même piège qu'aux tâches T4, T7 et T9.
@Transactional(noRollbackFor = BusinessException.class)
public class OneTimeCodeService {

    private static final Logger log = LoggerFactory.getLogger(OneTimeCodeService.class);

    /** Durée de validité d'un code. */
    public static final Duration VALIDITE = Duration.ofMinutes(10);

    /** Essais tolérés sur un même code ; au-delà, il faut en demander un nouveau. */
    public static final int MAX_ESSAIS = 5;

    /** Fenêtre sur laquelle le quota de demandes est compté. */
    public static final Duration FENETRE_QUOTA = Duration.ofHours(1);

    private static final SecureRandom ALEA = new SecureRandom();

    private final CodeUsageUniqueRepository codes;
    private final PasswordService passwords;

    public OneTimeCodeService(CodeUsageUniqueRepository codes, PasswordService passwords) {
        this.codes = codes;
        this.passwords = passwords;
    }

    /**
     * Engendre un code et remplace celui qui était éventuellement en cours pour ce compte et
     * cet usage : en demander un nouveau annule le précédent, sinon cinq demandes donneraient
     * cinq codes acceptés en même temps.
     *
     * @param maxParHeure quota de demandes sur une heure, ou {@code null} pour n'en poser aucun
     * @return le code en clair, à envoyer par courriel ; vide si le quota est épuisé
     */
    public Optional<String> emettre(TypeCompte typeCompte, String compteId,
                                    CodeUsageUnique.Usage usage, Integer maxParHeure) {
        LocalDateTime maintenant = LocalDateTime.now();
        CodeUsageUnique ligne = codes
                .findByTypeCompteAndCompteIdAndUsagePrevu(typeCompte, compteId, usage)
                .orElseGet(() -> CodeUsageUnique.builder()
                        .typeCompte(typeCompte)
                        .compteId(compteId)
                        .usagePrevu(usage)
                        .build());

        if (maxParHeure != null) {
            LocalDateTime debut = ligne.getDatePremiereDemande();
            if (debut == null || debut.plus(FENETRE_QUOTA).isBefore(maintenant)) {
                // Première demande, ou fenêtre écoulée : le compte repart de zéro.
                ligne.setDatePremiereDemande(maintenant);
                ligne.setDemandes(0);
            }
            if (ligne.getDemandes() >= maxParHeure) {
                log.warn("[CODE] Quota atteint pour {} {} ({} demandes) : rien n'est envoye",
                        typeCompte, compteId, ligne.getDemandes());
                codes.save(ligne);
                return Optional.empty();
            }
            ligne.setDemandes(ligne.getDemandes() + 1);
        }

        String code = String.format("%06d", ALEA.nextInt(1_000_000));
        ligne.setEmpreinte(passwords.encode(code));
        ligne.setDateFin(maintenant.plus(VALIDITE));
        ligne.setEssais(0);
        codes.save(ligne);
        return Optional.of(code);
    }

    /**
     * Vérifie le code saisi et le consomme : accepté, il disparaît et ne peut plus resservir.
     * Pour les opérations où la consommation doit attendre la réussite, voir
     * {@link #verifier} et {@link #supprimer}.
     *
     * @throws BusinessException {@link ErrorCode#CODE_NOT_REQUESTED} (409) si aucun code n'est
     *         en cours, {@link ErrorCode#CODE_EXPIRED} (409) passé dix minutes,
     *         {@link ErrorCode#CODE_TOO_MANY_ATTEMPTS} (409) au-delà de cinq essais, et
     *         {@link ErrorCode#CODE_INVALID} (400) sur un code faux, avec les essais restants
     *         dans {@code params}
     */
    public void consommer(TypeCompte typeCompte, String compteId, CodeUsageUnique.Usage usage, String code) {
        verifier(typeCompte, compteId, usage, code);
        supprimer(typeCompte, compteId, usage);
    }

    /**
     * Vérifie le code <b>sans le consommer</b> : il reste utilisable.
     *
     * <p>Sert aux opérations sensibles de la tâche T11, où le code est contrôlé avant que la
     * demande n'atteigne le code métier, et n'est consommé qu'une fois l'opération réussie.
     * Le consommer dès la vérification obligerait à en demander un nouveau chaque fois qu'une
     * règle métier refuse la demande — un montant hors des bornes, par exemple — alors que le
     * code n'y est pour rien.</p>
     *
     * <p>Un code faux compte quand même : les cinq essais protègent contre l'essai des
     * combinaisons, et les compter seulement à la consommation les rendrait sans effet.</p>
     */
    public void verifier(TypeCompte typeCompte, String compteId, CodeUsageUnique.Usage usage, String code) {
        CodeUsageUnique ligne = codes
                .findByTypeCompteAndCompteIdAndUsagePrevu(typeCompte, compteId, usage)
                .orElseThrow(() -> new BusinessException(ErrorCode.CODE_NOT_REQUESTED));

        if (ligne.getDateFin().isBefore(LocalDateTime.now())) {
            codes.delete(ligne);
            throw new BusinessException(ErrorCode.CODE_EXPIRED);
        }
        if (ligne.getEssais() >= MAX_ESSAIS) {
            codes.delete(ligne);
            throw new BusinessException(ErrorCode.CODE_TOO_MANY_ATTEMPTS);
        }
        if (!passwords.matches(code, ligne.getEmpreinte())) {
            ligne.setEssais(ligne.getEssais() + 1);
            codes.save(ligne);
            throw new BusinessException(ErrorCode.CODE_INVALID, "remaining", MAX_ESSAIS - ligne.getEssais());
        }
    }

    /** Efface le code en cours, vérifié ou non : il ne peut plus resservir. */
    public void supprimer(TypeCompte typeCompte, String compteId, CodeUsageUnique.Usage usage) {
        codes.findByTypeCompteAndCompteIdAndUsagePrevu(typeCompte, compteId, usage).ifPresent(codes::delete);
    }
}
