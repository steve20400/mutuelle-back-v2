package com.mutuelle.api.service;

import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.ParametresGeneraux;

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
        return repository.findBySingletonGuard((byte) 1)
                .orElseThrow(() -> new BusinessException(ErrorCode.SETTINGS_NOT_INITIALIZED));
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

        ParametresGeneraux enregistre = repository.save(existing);
        if (!changements.isEmpty()) {
            journal.record(ActionJournal.PARAMETRES_MODIFIES, "parametres", enregistre.getId(), null,
                    null, null, null, changements);
        }
        return enregistre;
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
