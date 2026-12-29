package com.mutuelle.api.repository;

import com.mutuelle.api.entity.InvitationInscription;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Invitations à s'inscrire (tâche T18). */
@Repository
public interface InvitationInscriptionRepository extends JpaRepository<InvitationInscription, String> {

    /** L'invitation que ce lien désigne, retrouvée par l'empreinte de son jeton. */
    Optional<InvitationInscription> findByEmpreinte(String empreinte);

    /** L'invitation en cours pour cette adresse, s'il y en a une. */
    Optional<InvitationInscription> findByCourrielIgnoreCaseAndStatutIn(
            String courriel, List<InvitationInscription.Statut> statuts);

    Page<InvitationInscription> findByStatutOrderByDateCreationDesc(
            InvitationInscription.Statut statut, Pageable pageable);

    Page<InvitationInscription> findAllByOrderByDateCreationDesc(Pageable pageable);
}
