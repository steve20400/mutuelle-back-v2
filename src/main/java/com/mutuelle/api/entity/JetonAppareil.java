package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Jeton d'un téléphone, pour lui envoyer des notifications (tâche T8).
 *
 * <p>Un jeton par appareil et par compte : le même téléphone peut servir à un membre et à un
 * poste du bureau. Le jeton lui-même n'est jamais renvoyé par l'API — il permettrait
 * d'envoyer des notifications à l'appareil de quelqu'un d'autre.</p>
 */
@Entity
@Table(name = "jetons_appareils")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JetonAppareil {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_compte", nullable = false, length = 10)
    private TypeCompte typeCompte;

    @Column(name = "compte_id", nullable = false, length = 36)
    private String compteId;

    @JsonIgnore
    @Column(name = "jeton", nullable = false, unique = true, length = 255)
    private String jeton;

    @Column(name = "plateforme", nullable = false, length = 20)
    @Builder.Default
    private String plateforme = "android";

    @Column(name = "langue", nullable = false, length = 2)
    @Builder.Default
    private String langue = "fr";

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(name = "date_dernier_vu", nullable = false)
    @Builder.Default
    private LocalDateTime dateDernierVu = LocalDateTime.now();
}
