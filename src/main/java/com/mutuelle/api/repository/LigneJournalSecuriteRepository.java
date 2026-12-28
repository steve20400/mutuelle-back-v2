package com.mutuelle.api.repository;

import com.mutuelle.api.entity.LigneJournalSecurite;
import com.mutuelle.api.entity.TypeCompte;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Lecture du journal de sécurité : toujours pour un seul compte, le sien (tâche T13). */
@Repository
public interface LigneJournalSecuriteRepository extends JpaRepository<LigneJournalSecurite, String> {

    Page<LigneJournalSecurite> findByTypeCompteAndCompteIdOrderByDateActionDesc(
            TypeCompte typeCompte, String compteId, Pageable pageable);
}
