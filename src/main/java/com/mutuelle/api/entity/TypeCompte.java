package com.mutuelle.api.entity;

/**
 * Sorte de compte visé par une notification (tâche T8).
 *
 * <p>Un membre et un poste du bureau se connectent séparément et reçoivent leurs propres
 * notifications. Un même téléphone peut servir aux deux : c'est ce couple, et non le seul
 * identifiant, qui désigne un destinataire.</p>
 */
public enum TypeCompte {
    MEMBRE("membre"),
    POSTE("poste");

    private final String code;

    TypeCompte(String code) {
        this.code = code;
    }

    /** Valeur écrite en base, en minuscules comme les autres énumérations du schéma. */
    public String code() {
        return code;
    }

    public static TypeCompte of(String code) {
        return POSTE.code.equals(code) ? POSTE : MEMBRE;
    }
}
