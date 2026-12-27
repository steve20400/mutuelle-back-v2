package com.mutuelle.api.repository;

import com.mutuelle.api.entity.CodeUsageUnique;
import com.mutuelle.api.entity.TypeCompte;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CodeUsageUniqueRepository extends JpaRepository<CodeUsageUnique, String> {

    Optional<CodeUsageUnique> findByTypeCompteAndCompteIdAndUsagePrevu(
            TypeCompte typeCompte, String compteId, CodeUsageUnique.Usage usagePrevu);
}
