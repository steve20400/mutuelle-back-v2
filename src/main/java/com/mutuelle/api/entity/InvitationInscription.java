package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Invitation à s'inscrire, envoyée par courriel (tâche T18).
 *
 * <p>Le secrétaire général saisissait lui-même chaque membre. La mutuelle vise environ deux cents
 * membres : outre le temps que cela prend, c'est lui qui se trompe sur le nom ou le numéro de
 * quelqu'un d'autre, et c'est le membre qui en subit les conséquences — une adresse mal recopiée,
 * et plus aucun courriel n'arrive. Désormais, <b>chacun remplit sa propre fiche</b> et le
 * secrétaire général n'a plus qu'à valider.</p>
 *
 * <p>Le lien mène à une <b>page web</b> et non à un écran de l'application : la personne invitée
 * n'a pas encore l'application, et c'est justement ce qu'on lui demande de rejoindre.</p>
 */
@Entity
@Table(name = "invitations_inscription")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InvitationInscription {

    /** Où en est l'invitation. */
    public enum Statut {
        /** Le lien est parti, personne n'a encore rempli la fiche. */
        ENVOYEE,
        /** La personne a rempli sa fiche ; le secrétaire général doit se prononcer. */
        REMPLIE,
        /** Validée : le compte du membre a été créé. */
        VALIDEE,
        /** Refusée par le secrétaire général, avec motif. */
        REFUSEE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    /** L'adresse invitée. Servira d'identifiant de connexion une fois le compte créé. */
    @Column(name = "courriel", nullable = false, columnDefinition = "citext")
    private String courriel;

    /** SHA-256 du jeton du lien. Le jeton lui-même n'existe que dans le courriel. */
    @JsonIgnore
    @Column(name = "empreinte", nullable = false, length = 64)
    private String empreinte;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 20)
    @Builder.Default
    private Statut statut = Statut.ENVOYEE;

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(name = "date_fin", nullable = false)
    private LocalDateTime dateFin;

    @Column(name = "date_remplissage")
    private LocalDateTime dateRemplissage;

    @Column(name = "date_decision")
    private LocalDateTime dateDecision;

    /** Le poste qui a invité, pour le journal des opérations. */
    @Column(name = "invite_par", length = 36)
    private String invitePar;

    // --- Ce que la personne remplit elle-même --------------------------------

    @Column(name = "nom", length = 100)
    private String nom;

    @Column(name = "prenom", length = 100)
    private String prenom;

    @Column(name = "telephone", length = 20)
    private String telephone;

    @Column(name = "motif_refus", length = 300)
    private String motifRefus;

    /** Le membre né de cette invitation, une fois validée. */
    @Column(name = "membre_id", length = 36)
    private String membreId;
}
