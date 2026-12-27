package com.mutuelle.api.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

/**
 * Préférence d'un compte pour un type de notification (tâche T8).
 *
 * <p>Une ligne n'existe que si la personne a changé quelque chose : en son absence, les
 * valeurs par défaut s'appliquent — notification sur le téléphone, pas de courriel, son
 * ordinaire. C'est ce qui évite de créer huit lignes pour chaque compte créé.</p>
 */
@Entity
@Table(name = "preferences_notifications")
@IdClass(PreferenceNotification.Cle.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PreferenceNotification {

    /** Clé composée : un compte, un type. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Cle implements Serializable {
        private TypeCompte typeCompte;
        private String compteId;
        private TypeNotification type;
    }

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "type_compte", nullable = false, length = 10)
    private TypeCompte typeCompte;

    @Id
    @Column(name = "compte_id", nullable = false, length = 36)
    private String compteId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 50)
    private TypeNotification type;

    @Column(name = "push", nullable = false)
    @Builder.Default
    private Boolean push = true;

    /** Envoi par courriel : effectif à la tâche T9, qui met en place le service d'envoi. */
    @Column(name = "courriel", nullable = false)
    @Builder.Default
    private Boolean courriel = false;

    /** Nom du canal Android, qui porte le son : changer de son revient à changer de canal. */
    @Column(name = "son", nullable = false, length = 30)
    @Builder.Default
    private String son = "mutuelle-default";
}
