package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "remboursements")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Remboursement implements OperationPayee {

    @Id
    @Column(name = "id", length = 36, nullable = false)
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

    @NotNull
    @Column(name = "date_remboursement", nullable = false)
    private LocalDateTime dateRemboursement;

    @NotNull
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "pret_id", nullable = false)
    private Pret pret;

    @NotNull
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exercice_id", nullable = false)
    private Exercice exercice;

    @NotNull
    @Column(name = "montant", nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    @NotNull
    @Column(name = "statut", nullable = false, length = 50)
    @Builder.Default
    private String statut = "en_attente_tr"; // "en_attente_tr", "valide_tr", "refuse_tr"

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
