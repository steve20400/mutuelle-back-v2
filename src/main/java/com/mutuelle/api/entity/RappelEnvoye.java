package com.mutuelle.api.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Rappel déjà envoyé, pour ne pas le répéter (tâche T8).
 *
 * <p>La tâche programmée tourne tous les matins : sans cette trace, un emprunt dont
 * l'échéance approche recevrait le même rappel chaque jour. {@code decalageJours} vaut 7, 3,
 * 1 ou 0 — un rappel J-7 et un rappel J-1 sont deux lignes différentes pour la même
 * échéance.</p>
 */
@Entity
@Table(name = "rappels_envoyes")
@IdClass(RappelEnvoye.Cle.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RappelEnvoye {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Cle implements Serializable {
        private TypeNotification type;
        private String cibleId;
        private Integer decalageJours;
    }

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 50)
    private TypeNotification type;

    /** Identifiant de ce qui arrive à échéance : un emprunt, un membre pour la solidarité. */
    @Id
    @Column(name = "cible_id", nullable = false, length = 36)
    private String cibleId;

    @Id
    @Column(name = "decalage_jours", nullable = false)
    private Integer decalageJours;

    @CreationTimestamp
    @Column(name = "date_envoi", nullable = false, updatable = false)
    private LocalDateTime dateEnvoi;
}
