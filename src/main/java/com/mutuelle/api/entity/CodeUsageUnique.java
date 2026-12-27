package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Code à usage unique envoyé par courriel (tâche T9).
 *
 * <p>Six chiffres, valables dix minutes, cinq essais au plus. Seule son <b>empreinte</b> est
 * conservée : un code en clair en base serait lisible par qui accède à la base, et il suffit
 * pour vérifier une adresse — ou, à la tâche T10, pour changer un mot de passe oublié.</p>
 *
 * <p>Un seul code valable à la fois par compte et par usage : en demander un nouveau remplace
 * le précédent, sinon cinq demandes donneraient cinq codes acceptés en même temps.</p>
 */
@Entity
@Table(name = "codes_usage_unique")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CodeUsageUnique {

    /** Ce à quoi le code sert. Un compte peut avoir un code valable par usage, pas davantage. */
    public enum Usage {
        /** Confirmer que l'adresse courriel est bien celle du membre (tâche T9). */
        VERIFICATION_COURRIEL,
        /** Changer son mot de passe en étant connecté (tâche T10). */
        CHANGEMENT_MOT_DE_PASSE,
        /** Retrouver l'accès à un compte dont le mot de passe est oublié (tâche T10). */
        MOT_DE_PASSE_OUBLIE,
        /** Confirmer une opération sensible avant qu'elle ne soit enregistrée (tâche T11). */
        OPERATION_SENSIBLE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_compte", nullable = false, length = 10)
    private TypeCompte typeCompte;

    @Column(name = "compte_id", nullable = false, length = 36)
    private String compteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "usage_prevu", nullable = false, length = 40)
    private Usage usagePrevu;

    @JsonIgnore
    @Column(name = "empreinte", nullable = false, length = 100)
    private String empreinte;

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(name = "date_fin", nullable = false)
    private LocalDateTime dateFin;

    @Column(name = "essais", nullable = false)
    @Builder.Default
    private Integer essais = 0;

    /**
     * Demandes de code faites dans la fenêtre en cours. Le mot de passe oublié envoie un
     * courriel à chaque demande : sans quota, taper l'adresse de quelqu'un en boucle remplit
     * sa boîte aux lettres et abîme la réputation du domaine d'expédition (tâche T10).
     */
    @Column(name = "demandes", nullable = false)
    @Builder.Default
    private Integer demandes = 0;

    /**
     * Début de la fenêtre d'une heure du quota. Distincte de {@link #dateCreation} : la ligne
     * est réutilisée d'une demande à l'autre, alors que la fenêtre, elle, redémarre. À NULL sur
     * les lignes antérieures, ce que le code lit comme une première demande.
     */
    @Column(name = "date_premiere_demande")
    private LocalDateTime datePremiereDemande;
}
