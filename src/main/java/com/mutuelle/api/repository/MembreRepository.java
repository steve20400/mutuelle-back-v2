package com.mutuelle.api.repository;

import com.mutuelle.api.entity.Membre;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;

@Repository
public interface MembreRepository extends JpaRepository<Membre, String> {
    Optional<Membre> findByCouriel(String couriel);
    long countByEtat(String etat);
    long countByEtatNot(String etat);
    boolean existsByDetteGreaterThan(BigDecimal val);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Membre m SET m.detteSolidarite = m.detteSolidarite + :partSolidarite
            WHERE m.etat <> 'Inactif'
            """)
    void appliquerPartSolidariteOuvertureExercice(@Param("partSolidarite") BigDecimal partSolidarite);

    /** Renflouement inscription : uniquement les membres actifs (etat <> Inactif). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Membre m SET m.detteInscription = m.detteInscription + :partInscription
            WHERE m.etat <> 'Inactif'
            """)
    void appliquerPartInscriptionOuvertureExercice(@Param("partInscription") BigDecimal partInscription);

    /**
     * Recalcule état et drapeaux de paiement à partir des dettes courantes.
     *
     * <p>Le seuil de désactivation est <b>passé en paramètre</b> et non écrit dans la requête : il
     * se règle en assemblée (migration V37), et le laisser ici en dur obligerait à le changer à
     * deux endroits — c'était le cas, et personne ne pouvait dire lequel s'appliquait.</p>
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Membre m SET
                m.solidaritePayee = CASE WHEN m.detteSolidarite > 0 THEN false ELSE m.solidaritePayee END,
                m.inscriptionPayee = CASE WHEN m.detteInscription > 0 THEN false ELSE m.inscriptionPayee END,
                m.etat = CASE
                    WHEN m.detteSolidarite >= :seuilDesactivation THEN 'Inactif'
                    WHEN m.detteSolidarite > 0 THEN 'non a jour'
                    ELSE 'a jour'
                END
            """)
    void recalculerEtatApresOuvertureExercice(@Param("seuilDesactivation") BigDecimal seuilDesactivation);

    /**
     * Version du jeton en vigueur, lue seule (tâche T10). Le filtre qui refuse les jetons
     * caducs s'exécute à chaque demande authentifiée : il lit une colonne sur la clé primaire,
     * et jamais l'entité entière avec ses relations.
     */
    @Query("SELECT c.versionJeton FROM Membre c WHERE c.id = :id")
    Optional<Integer> versionJetonDe(@Param("id") String id);
}
