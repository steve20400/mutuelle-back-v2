package com.mutuelle.api.entity;

/**
 * Opérateur de téléphonie qui conduit le paiement (tâche T16).
 *
 * <p>Les deux couvrent la quasi-totalité des comptes au Cameroun. Leurs interfaces diffèrent dans
 * le détail — MTN demande un code sur le téléphone, Orange ouvre une page web — mais toutes deux
 * suivent le même schéma : <b>on demande, la réponse arrive plus tard</b>.</p>
 */
public enum Operateur {

    /** MTN Mobile Money, interface « Collections ». */
    MTN_MOMO("MTN MoMo"),

    /** Orange Money, interface « Web Payment ». */
    ORANGE_MONEY("Orange Money");

    private final String nom;

    Operateur(String nom) {
        this.nom = nom;
    }

    /** Nom tel qu'il s'affiche au membre. */
    public String nom() {
        return nom;
    }
}
