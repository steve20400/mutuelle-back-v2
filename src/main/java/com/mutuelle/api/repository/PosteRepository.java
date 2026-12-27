package com.mutuelle.api.repository;

import com.mutuelle.api.entity.IntitulePoste;
import com.mutuelle.api.entity.Poste;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PosteRepository extends JpaRepository<Poste, String> {
    Optional<Poste> findByLogin(String login);
    Optional<Poste> findByIntitule(IntitulePoste intitule);

    /**
     * Version du jeton en vigueur, lue seule (tâche T10). Le filtre qui refuse les jetons
     * caducs s'exécute à chaque demande authentifiée : il lit une colonne sur la clé primaire,
     * et jamais l'entité entière avec ses relations.
     */
    @Query("SELECT c.versionJeton FROM Poste c WHERE c.id = :id")
    Optional<Integer> versionJetonDe(@Param("id") String id);
}
