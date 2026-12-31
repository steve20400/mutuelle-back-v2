package com.mutuelle.api.service;

import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.entity.SeuilDesactivation;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ParametresGenerauxService {

    @Autowired
    private ParametresGenerauxRepository repository;

    @Autowired
    private AuditService journal;

    public ParametresGeneraux getParametres() {
        ParametresGeneraux parametres = repository.findBySingletonGuard((byte) 1)
                .orElseThrow(() -> new BusinessException(ErrorCode.SETTINGS_NOT_INITIALIZED));
        // Le seuil de desactivation (T20) est lu depuis un rappel JPA, qui ne recoit aucun
        // service par injection : on le tient a jour ici. Les parametres sont lus a presque
        // toutes les operations d'argent, donc la valeur suit — y compris apres une
        // modification faite directement en base.
        SeuilDesactivation.definir(parametres.getSeuilDesactivation());
        return parametres;
    }

    /**
     * Seuil au-dessus duquel une opération devient sensible (tâche T11), ou vide tant que les
     * paramètres n'ont pas été initialisés.
     *
     * <p>Vide plutôt qu'une erreur : la lecture sert à <i>renforcer</i> une exigence, et faire
     * échouer l'opération sur l'absence de paramètres donnerait un message incompréhensible là
     * où l'opération elle-même dira clairement ce qui manque.</p>
     */
    public Optional<BigDecimal> seuilOperationSensible() {
        return repository.findBySingletonGuard((byte) 1)
                .map(ParametresGeneraux::getSeuilOperationSensible);
    }

    public ParametresGeneraux updateParametres(ParametresGeneraux updated) {
        ParametresGeneraux existing = getParametres();

        // Ce qui change, relevé AVANT de modifier quoi que ce soit (tâche T13). Les paramètres
        // se décident en assemblée : le commissaire aux comptes doit pouvoir retrouver qui a
        // changé un taux, quand, et de quelle valeur à quelle valeur.
        Map<String, Object> changements = new LinkedHashMap<>();
        noter(changements, "montantInscription", existing.getMontantInscription(), updated.getMontantInscription());
        noter(changements, "mensualiteRenflouement", existing.getMensualiteRenflouement(), updated.getMensualiteRenflouement());
        noter(changements, "nbMoisRenflouement", existing.getNbMoisRenflouement(), updated.getNbMoisRenflouement());
        noter(changements, "complementRenflouement", existing.getComplementRenflouement(), updated.getComplementRenflouement());
        noter(changements, "forfaitRenflouement", existing.getForfaitRenflouement(), updated.getForfaitRenflouement());
        noter(changements, "montantSolidarite", existing.getMontantSolidarite(), updated.getMontantSolidarite());
        noter(changements, "tauxInteretEmprunts", existing.getTauxInteretEmprunts(), updated.getTauxInteretEmprunts());
        noter(changements, "montantPenaliteRetard", existing.getMontantPenaliteRetard(), updated.getMontantPenaliteRetard());
        noter(changements, "facteurEmprunt", existing.getFacteurEmprunt(), updated.getFacteurEmprunt());
        noter(changements, "dureeMaximaleEmprunt", existing.getDureeMaximaleEmprunt(), updated.getDureeMaximaleEmprunt());
        noter(changements, "seuilOperationSensible", existing.getSeuilOperationSensible(), updated.getSeuilOperationSensible());
        noter(changements, "seuilDesactivation", existing.getSeuilDesactivation(), updated.getSeuilDesactivation());
        // Les huit bornes de montant (tache T6). Elles etaient bien en base, mais cette route ne
        // les recopiait pas : pour les changer il fallait toucher la base directement, ce qui
        // vidait la tache de son objet — ces bornes se decident en assemblee.
        noter(changements, "montantMinEpargne", existing.getMontantMinEpargne(), updated.getMontantMinEpargne());
        noter(changements, "montantMaxEpargne", existing.getMontantMaxEpargne(), updated.getMontantMaxEpargne());
        noter(changements, "montantMinEmprunt", existing.getMontantMinEmprunt(), updated.getMontantMinEmprunt());
        noter(changements, "montantMaxEmprunt", existing.getMontantMaxEmprunt(), updated.getMontantMaxEmprunt());
        noter(changements, "montantMinRetrait", existing.getMontantMinRetrait(), updated.getMontantMinRetrait());
        noter(changements, "montantMaxRetrait", existing.getMontantMaxRetrait(), updated.getMontantMaxRetrait());
        noter(changements, "montantMinRemboursement", existing.getMontantMinRemboursement(), updated.getMontantMinRemboursement());
        noter(changements, "montantMinSolidarite", existing.getMontantMinSolidarite(), updated.getMontantMinSolidarite());

        
        existing.setMontantInscription(updated.getMontantInscription());
        if (updated.getMensualiteRenflouement() != null) {
            existing.setMensualiteRenflouement(updated.getMensualiteRenflouement());
        }
        if (updated.getNbMoisRenflouement() != null) {
            existing.setNbMoisRenflouement(updated.getNbMoisRenflouement());
        }
        if (updated.getComplementRenflouement() != null) {
            existing.setComplementRenflouement(updated.getComplementRenflouement());
        }
        if (updated.getForfaitRenflouement() != null) {
            existing.setForfaitRenflouement(updated.getForfaitRenflouement());
        }
        existing.setMontantSolidarite(updated.getMontantSolidarite());
        existing.setTauxInteretEmprunts(updated.getTauxInteretEmprunts());
        existing.setMontantPenaliteRetard(updated.getMontantPenaliteRetard());
        existing.setFacteurEmprunt(updated.getFacteurEmprunt());
        existing.setDureeMaximaleEmprunt(updated.getDureeMaximaleEmprunt());
        // Seuil des opérations sensibles (tâche T11) : réglé en assemblée, donc modifiable ici.
        // Gardé tel quel quand la demande ne le porte pas, pour qu'une modification d'un autre
        // paramètre ne le remette pas à sa valeur d'origine.
        if (updated.getSeuilOperationSensible() != null) {
            existing.setSeuilOperationSensible(updated.getSeuilOperationSensible());
        }
        // Seuil de desactivation (tache T20, migration V37) : meme principe.
        if (updated.getSeuilDesactivation() != null) {
            existing.setSeuilDesactivation(updated.getSeuilDesactivation());
        }
        // Les bornes de montant (tache T6). Chacune se garde telle quelle quand la demande ne la
        // porte pas : modifier un taux ne doit pas remettre les huit bornes a leur valeur d'origine.
        if (updated.getMontantMinEpargne() != null) {
            existing.setMontantMinEpargne(updated.getMontantMinEpargne());
        }
        if (updated.getMontantMaxEpargne() != null) {
            existing.setMontantMaxEpargne(updated.getMontantMaxEpargne());
        }
        if (updated.getMontantMinEmprunt() != null) {
            existing.setMontantMinEmprunt(updated.getMontantMinEmprunt());
        }
        if (updated.getMontantMaxEmprunt() != null) {
            existing.setMontantMaxEmprunt(updated.getMontantMaxEmprunt());
        }
        if (updated.getMontantMinRetrait() != null) {
            existing.setMontantMinRetrait(updated.getMontantMinRetrait());
        }
        if (updated.getMontantMaxRetrait() != null) {
            existing.setMontantMaxRetrait(updated.getMontantMaxRetrait());
        }
        if (updated.getMontantMinRemboursement() != null) {
            existing.setMontantMinRemboursement(updated.getMontantMinRemboursement());
        }
        if (updated.getMontantMinSolidarite() != null) {
            existing.setMontantMinSolidarite(updated.getMontantMinSolidarite());
        }
        // Un maximum sous son minimum rendrait tout un type de demande impossible. La base le
        // refuse deja ; on le dit ici avec un message clair, plutot qu'une erreur de base.
        verifierLesBornes(existing);

        ParametresGeneraux enregistre = repository.save(existing);
        SeuilDesactivation.definir(enregistre.getSeuilDesactivation());
        if (!changements.isEmpty()) {
            journal.record(ActionJournal.PARAMETRES_MODIFIES, "parametres", enregistre.getId(), null,
                    null, null, null, changements);
        }
        return enregistre;
    }

    /**
     * Refuse un maximum passé sous son minimum (tâche T6).
     *
     * <p>La base porte déjà la contrainte, mais elle répondrait par une erreur de base de données
     * illisible pour celui qui règle les montants. Le refus est donc dit ici, dans les mots du
     * catalogue de messages.</p>
     */
    private static void verifierLesBornes(ParametresGeneraux p) {
        exigerOrdre("epargne", p.getMontantMinEpargne(), p.getMontantMaxEpargne());
        exigerOrdre("emprunt", p.getMontantMinEmprunt(), p.getMontantMaxEmprunt());
        exigerOrdre("retrait", p.getMontantMinRetrait(), p.getMontantMaxRetrait());
    }

    private static void exigerOrdre(String quoi, BigDecimal minimum, BigDecimal maximum) {
        if (minimum != null && maximum != null && maximum.compareTo(minimum) < 0) {
            // La forme a trois paires n'existe pas : BusinessException s'arrete a deux.
            throw new BusinessException(ErrorCode.AMOUNT_RANGE_INVALID,
                    Map.of("operation", quoi, "minimum", minimum, "maximum", maximum));
        }
    }

    /**
     * Note un paramètre dans le relevé des changements, et seulement s'il change réellement.
     *
     * <p>Les valeurs sont écrites en texte : le journal doit rester lisible dans dix ans, même si
     * le type du paramètre a changé entre-temps.</p>
     */
    private static void noter(Map<String, Object> changements, String nom, Object avant, Object apres) {
        if (apres != null && !apres.equals(avant)) {
            changements.put(nom, Map.of("avant", String.valueOf(avant), "apres", String.valueOf(apres)));
        }
    }
}
