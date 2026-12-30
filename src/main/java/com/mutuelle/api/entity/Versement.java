package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "versements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Versement implements OperationPayee {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    /**
     * Compteur de modifications, géré par Hibernate (tâche T0). Deux validations
     * simultanées de la même ligne ne peuvent plus aboutir toutes les deux : la
     * seconde ne retrouve pas sa version et reçoit 409 OPERATION_ALREADY_PROCESSED.
     * Jamais renseigné à la main.
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @NotNull(message = "Le montant du versement est obligatoire")
    @DecimalMin(value = "0.01", message = "Le montant du versement doit être supérieur à 0")
    @Column(name = "montant", nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    @CreationTimestamp
    @Column(name = "date_versement", nullable = false, updatable = false)
    private LocalDateTime dateVersement;

    @NotNull(message = "Le membre effectuant le versement est obligatoire")
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "membre_id", nullable = false)
    private Membre membre;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "exercice_id", nullable = false)
    private Exercice exercice;

    @NotNull(message = "La raison du versement est obligatoire")
    @Enumerated(EnumType.STRING)
    @Column(name = "raison", nullable = false, length = 50)
    private RaisonVersement raison;

    @NotNull(message = "Le statut du versement est obligatoire")
    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 50)
    private StatutVersement statut;

    @Column(name = "description", length = 512)
    private String description;

    /**
     * Pourquoi la demande a été refusée, tel que le bureau l'a écrit (tâche T15). Montré au
     * membre : un refus sans motif l'oblige à aller demander, ce qui est précisément ce que
     * l'application devait éviter. Nul tant qu'il n'y a pas eu de refus.
     */
    @Column(name = "motif_refus", length = 300)
    private String motifRefus;

    // --- Moyen de paiement (tâche T19) --------------------------------------

    /**
     * Comment l'argent passe : Mobile Money, ou espèces. Nul pour les opérations antérieures à
     * la tâche T19 — on n'invente pas un choix que personne n'a fait.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "moyen_paiement", length = 20)
    private MoyenPaiement moyenPaiement;

    /**
     * À qui les espèces sont remises : trésorier, secrétaire général, ou autre responsable
     * désigné. N'a de sens qu'en espèces — en Mobile Money, l'argent ne passe par les mains de
     * personne, et la base refuse d'ailleurs la combinaison.
     */
    @Column(name = "remis_a", length = 40)
    private String remisA;
}
