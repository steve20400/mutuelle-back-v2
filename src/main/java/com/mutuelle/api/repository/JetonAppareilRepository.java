package com.mutuelle.api.repository;

import com.mutuelle.api.entity.JetonAppareil;
import com.mutuelle.api.entity.TypeCompte;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface JetonAppareilRepository extends JpaRepository<JetonAppareil, String> {

    List<JetonAppareil> findByTypeCompteAndCompteId(TypeCompte typeCompte, String compteId);

    Optional<JetonAppareil> findByJeton(String jeton);

    void deleteByJeton(String jeton);
}
