package com.mutuelle.api.repository;

import com.mutuelle.api.entity.RappelEnvoye;
import com.mutuelle.api.entity.TypeNotification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RappelEnvoyeRepository extends JpaRepository<RappelEnvoye, RappelEnvoye.Cle> {

    boolean existsByTypeAndCibleIdAndDecalageJours(TypeNotification type, String cibleId, Integer decalageJours);
}
