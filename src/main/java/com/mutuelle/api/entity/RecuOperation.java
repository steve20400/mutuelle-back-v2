package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Reçu d'une opération d'argent, et lien qui permet de la contester (tâche T11).
 *
 * <p>Les protections d'avant l'opération — code secret, code reçu par courriel — ne valent
 * que si la personne est prévenue de ce qui s'est passé sur son compte. Chaque opération
 * donne donc lieu à un reçu envoyé par courriel, portant un lien « Ce n'est pas moi ».</p>
 *
 * <p>Ce que le lien fait dépend de l'état de l'opération, et c'est tout son intérêt ici : le
 * trésorier valide, donc une demande est presque toujours encore en attente, et le lien
 * l'<b>annule avant que l'argent ne bouge</b>. Si elle est déjà exécutée, il <b>bloque le
 * compte</b> et prévient le trésorier et le président. Il ne promet jamais un remboursement :
 * la mutuelle ne peut pas rendre un argent déjà sorti de la caisse.</p>
 *
 * <p>Usage unique, vingt-quatre heures. Seule l'empreinte du jeton est conservée.</p>
 */
@Entity
@Table(name = "recus_operation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecuOperation {

    /** Ce que le lien a provoqué, une fois suivi. */
    public enum Suite {
        /** L'opération était encore en attente : elle a été annulée. */
        ANNULEE,
        /** L'opération était déjà exécutée : le compte est bloqué et le bureau prévenu. */
        COMPTE_BLOQUE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_operation", nullable = false, length = 20)
    private TypeOperation typeOperation;

    /** Identifiant de l'opération dans sa propre table. */
    @Column(name = "operation_id", nullable = false, length = 36)
    private String operationId;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "membre_id", nullable = false)
    private Membre membre;

    @Column(name = "montant", nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    /**
     * Nom court de l'opération : {@code epargne}, {@code retrait}, {@code pret}… Le reçu doit
     * pouvoir dire de quoi il parle, et les trois tables d'opérations ne partagent aucun champ
     * commun qui le donne. Traduit à l'affichage par la clé {@code operation.<nom>}.
     */
    @Column(name = "libelle", length = 40)
    private String libelle;

    /** SHA-256 du jeton du lien, en hexadécimal. Le jeton lui-même n'existe que dans le courriel. */
    @JsonIgnore
    @Column(name = "empreinte", nullable = false, length = 64)
    private String empreinte;

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(name = "date_fin", nullable = false)
    private LocalDateTime dateFin;

    /** Renseignée dès que le lien a été suivi : il ne sert qu'une fois. */
    @Column(name = "date_utilisation")
    private LocalDateTime dateUtilisation;

    @Enumerated(EnumType.STRING)
    @Column(name = "suite", length = 20)
    private Suite suite;
}
