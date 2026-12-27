package com.mutuelle.api.entity;

/**
 * Sorte de compte visé par une notification (tâche T8).
 *
 * <p>Un membre et un poste du bureau se connectent séparément et reçoivent leurs propres
 * notifications. Un même téléphone peut servir aux deux : c'est ce couple, et non le seul
 * identifiant, qui désigne un destinataire.</p>
 *
 * <p>Enregistré sous le nom de la constante, en majuscules, comme les autres énumérations
 * du schéma.</p>
 */
public enum TypeCompte {
    MEMBRE,
    POSTE
}
