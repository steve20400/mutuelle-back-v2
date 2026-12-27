package com.mutuelle.api.repository;

import com.mutuelle.api.entity.Pret;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface PretRepository extends JpaRepository<Pret, String> {
    List<Pret> findByMembreIdAndStatut(String membreId, String statut);
    List<Pret> findByMembreIdOrderByDatePretDesc(String membreId);
    List<Pret> findAllByOrderByDatePretDesc();
    boolean existsByStatut(String statut);

    /** Emprunts non remboursés dont l'échéance tombe dans la journée indiquée (tâche T8). */
    List<Pret> findByStatutAndDateEcheanceBetween(String statut, LocalDateTime debut, LocalDateTime fin);
}
