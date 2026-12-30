package com.mutuelle.api.repository;

import com.mutuelle.api.entity.EtatPaiement;
import com.mutuelle.api.entity.PaiementOperateur;
import com.mutuelle.api.entity.TypeOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaiementOperateurRepository extends JpaRepository<PaiementOperateur, String> {

    /** Le paiement que cette référence désigne. C'est aussi ce qui garantit l'idempotence. */
    Optional<PaiementOperateur> findByReference(String reference);

    /** Le rappel de l'opérateur arrive par un jeton : on retrouve le paiement par son empreinte. */
    Optional<PaiementOperateur> findByJetonRappelEmpreinte(String empreinte);

    /** Les paiements d'une opération, du plus récent au plus ancien. */
    List<PaiementOperateur> findByTypeOperationAndOperationIdOrderByDateDemandeDesc(
            TypeOperation typeOperation, String operationId);

    /**
     * Les paiements qui attendent encore une réponse, les plus anciens d'abord.
     *
     * <p>C'est la liste que la reprise réinterroge. Elle existe parce que notre serveur s'endort
     * après un quart d'heure sans visite : un rappel reçu pendant son sommeil est perdu, et
     * l'interrogation est donc le mécanisme principal, non un filet de secours.</p>
     */
    List<PaiementOperateur> findByEtatOrderByDateDemandeAsc(EtatPaiement etat);

    /** Compte des paiements d'un membre depuis une date : sert à limiter les demandes en rafale. */
    long countByMembreIdAndDateDemandeAfter(String membreId, LocalDateTime depuis);
}
