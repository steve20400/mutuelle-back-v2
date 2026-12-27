package com.mutuelle.api.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Notification enregistrée, pour le centre de notifications (tâche T8).
 *
 * <p>Le texte n'est pas conservé : seulement le type et ses valeurs. Une notification de
 * l'an dernier s'affiche donc dans la langue choisie aujourd'hui, et reformuler un message
 * vaut pour tout l'historique.</p>
 */
@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification {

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
    @Column(name = "type", nullable = false, length = 50)
    private TypeNotification type;

    // Hibernate sait écrire une carte en JSON depuis sa version 6 : pas besoin d'une
    // bibliothèque de plus pour cela.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "parametres", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> parametres = Map.of();

    /** Écran à ouvrir, recopié du type au moment de l'envoi. */
    @Column(name = "route", length = 200)
    private String route;

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(name = "date_lecture")
    private LocalDateTime dateLecture;
}
