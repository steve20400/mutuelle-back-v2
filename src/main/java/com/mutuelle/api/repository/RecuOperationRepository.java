package com.mutuelle.api.repository;

import com.mutuelle.api.entity.RecuOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RecuOperationRepository extends JpaRepository<RecuOperation, String> {

    /** Le reçu que ce lien désigne. Retrouvé par l'empreinte du jeton, et par rien d'autre. */
    Optional<RecuOperation> findByEmpreinte(String empreinte);
}
