package com.mutuelle.api.repository;

import com.mutuelle.api.entity.Notification;
import com.mutuelle.api.entity.TypeCompte;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, String> {

    Page<Notification> findByTypeCompteAndCompteIdOrderByDateCreationDesc(
            TypeCompte typeCompte, String compteId, Pageable pageable);

    long countByTypeCompteAndCompteIdAndDateLectureIsNull(TypeCompte typeCompte, String compteId);
}
