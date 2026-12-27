package com.mutuelle.api.entity;

/**
 * Les trois familles d'opérations d'argent, telles qu'un reçu les désigne (tâche T11).
 *
 * <p>Il n'y a pas de table commune aux versements, aux sorties et aux remboursements : le
 * reçu porte donc le type et l'identifiant, et c'est lui qui sait dans quelle table aller
 * chercher l'opération quand le lien « Ce n'est pas moi » est suivi.</p>
 */
public enum TypeOperation {

    /** Argent qui entre : inscription, solidarité, épargne. */
    VERSEMENT("/(member)/(tabs)/payments"),

    /** Argent qui sort : retrait, prêt, aide. */
    SORTIE("/(member)/(tabs)/requests"),

    /** Remboursement d'un emprunt. */
    REMBOURSEMENT("/(member)/(tabs)/loans");

    private final String route;

    TypeOperation(String route) {
        this.route = route;
    }

    /** Écran de l'application où l'opération se consulte. */
    public String route() {
        return route;
    }
}
