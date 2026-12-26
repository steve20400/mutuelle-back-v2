package com.mutuelle.api.service;

import com.mutuelle.api.entity.ParametresGeneraux;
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
        
        return repository.save(existing);
    }
}
