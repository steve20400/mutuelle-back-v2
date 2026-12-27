package com.mutuelle.api.repository;

import com.mutuelle.api.entity.PreferenceNotification;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.entity.TypeNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PreferenceNotificationRepository
        extends JpaRepository<PreferenceNotification, PreferenceNotification.Cle> {

    List<PreferenceNotification> findByTypeCompteAndCompteId(TypeCompte typeCompte, String compteId);

    Optional<PreferenceNotification> findByTypeCompteAndCompteIdAndType(
            TypeCompte typeCompte, String compteId, TypeNotification type);
}
