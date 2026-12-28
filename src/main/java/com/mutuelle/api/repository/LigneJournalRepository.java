package com.mutuelle.api.repository;

import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.LigneJournal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * Lecture du journal des opérations (tâche T13).
 *
 * <p>Aucune méthode d'écriture autre que l'ajout : la table est en ajout seulement, et la base
 * elle-même refuse les modifications. {@code JpaRepository} en expose malgré tout
 * ({@code delete}, {@code saveAll}…) ; les appeler échouerait sur le déclencheur, ce qui est la
 * garantie recherchée — elle ne dépend pas de notre discipline.</p>
 */
@Repository
public interface LigneJournalRepository extends JpaRepository<LigneJournal, String> {

    /**
     * Les lignes du journal, filtrées par ce que l'écran demande. Chaque filtre est facultatif :
     * à {@code null}, il ne restreint rien. Une seule requête plutôt que huit combinaisons de
     * méthodes dérivées.
     */
    @Query("""
            SELECT l FROM LigneJournal l
            WHERE (:depuis IS NULL OR l.dateAction >= :depuis)
              AND (:jusqua IS NULL OR l.dateAction <= :jusqua)
              AND (:action IS NULL OR l.action = :action)
              AND (:membreId IS NULL OR l.membreId = :membreId)
            ORDER BY l.dateAction DESC
            """)
    Page<LigneJournal> rechercher(@Param("depuis") LocalDateTime depuis,
                                  @Param("jusqua") LocalDateTime jusqua,
                                  @Param("action") ActionJournal action,
                                  @Param("membreId") String membreId,
                                  Pageable pageable);
}
