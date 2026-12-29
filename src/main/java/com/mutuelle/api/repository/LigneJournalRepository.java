package com.mutuelle.api.repository;

import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.LigneJournal;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Lecture du journal des opérations (tâche T13).
 *
 * <p>Aucune méthode d'écriture autre que l'ajout : la table est en ajout seulement, et la base
 * elle-même refuse les modifications. {@code JpaRepository} en expose malgré tout
 * ({@code delete}, {@code saveAll}…) ; les appeler échouerait sur le déclencheur, ce qui est la
 * garantie recherchée — elle ne dépend pas de notre discipline.</p>
 */
@Repository
public interface LigneJournalRepository extends JpaRepository<LigneJournal, String>,
        JpaSpecificationExecutor<LigneJournal> {

    /**
     * Le filtre de l'écran du journal : période, type d'action, membre, chacun facultatif.
     *
     * <p><b>Construit en Java et non en JPQL</b>, et pour une raison précise : une condition du
     * genre {@code (:depuis IS NULL OR l.dateAction >= :depuis)} produit du SQL où le même
     * paramètre n'apparaît, dans sa première occurrence, que face à {@code IS NULL}. PostgreSQL
     * refuse alors la requête — « could not determine data type of parameter $1 » — faute de
     * pouvoir en deviner le type. Ici, un filtre absent ne produit tout simplement aucune
     * condition : la requête est plus courte, et le problème ne se pose pas.</p>
     */
    static Specification<LigneJournal> filtre(LocalDateTime depuis, LocalDateTime jusqua,
                                              ActionJournal action, String membreId) {
        return (racine, requete, constructeur) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (depuis != null) {
                conditions.add(constructeur.greaterThanOrEqualTo(racine.get("dateAction"), depuis));
            }
            if (jusqua != null) {
                conditions.add(constructeur.lessThanOrEqualTo(racine.get("dateAction"), jusqua));
            }
            if (action != null) {
                conditions.add(constructeur.equal(racine.get("action"), action));
            }
            if (membreId != null && !membreId.isBlank()) {
                conditions.add(constructeur.equal(racine.get("membreId"), membreId));
            }
            return constructeur.and(conditions.toArray(Predicate[]::new));
        };
    }
}
