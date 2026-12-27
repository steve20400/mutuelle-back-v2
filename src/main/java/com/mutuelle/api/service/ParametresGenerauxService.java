package com.mutuelle.api.service;

import com.mutuelle.api.entity.ParametresGeneraux;

import java.math.BigDecimal;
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

        return repository.save(existing);
    }
}
