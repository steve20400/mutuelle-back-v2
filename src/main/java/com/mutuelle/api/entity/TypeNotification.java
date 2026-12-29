package com.mutuelle.api.entity;

/**
 * Les événements qui donnent lieu à une notification (tâche T8).
 *
 * <p>Le texte n'est pas ici : il vit dans {@code i18n/messages.properties}, sous les clés
 * {@code notification.<TYPE>.titre} et {@code notification.<TYPE>.corps}. Seul le type est
 * enregistré en base, avec ses valeurs — une notification de l'an dernier s'affiche ainsi
 * dans la langue choisie aujourd'hui, et reformuler un message vaut pour tout l'historique.</p>
 *
 * <p>Le nom ne change jamais une fois publié : il est écrit en base et dans les préférences
 * des comptes.</p>
 */
public enum TypeNotification {

    /** Une demande vient d'arriver, à l'attention du poste qui doit la traiter. */
    DEMANDE_RECUE("/(board)/(tabs)/payments"),
    /** La demande du membre a été acceptée. */
    DEMANDE_ACCEPTEE("/(member)/(tabs)/requests"),
    /** La demande du membre a été refusée. */
    DEMANDE_REFUSEE("/(member)/(tabs)/requests"),
    /** Un emprunt vient d'être accordé au membre. */
    PRET_ACCORDE("/(member)/(tabs)/loans"),
    /** Échéance d'emprunt qui approche ou qui tombe aujourd'hui. */
    ECHEANCE_PRET("/(member)/(tabs)/loans"),
    /** Date limite de la solidarité qui approche. */
    ECHEANCE_SOLIDARITE("/(member)/(tabs)/payments"),
    /** Connexion depuis un téléphone encore jamais vu : alerte de sécurité. */
    NOUVEL_APPAREIL("/account"),
    /** Compte fermé après cinq mots de passe faux. */
    COMPTE_VERROUILLE("/account"),
    /** Un membre déclare ne pas être à l'origine d'une opération : alerte au bureau (T11). */
    OPERATION_CONTESTEE("/(board)/(tabs)/payments"),
    /** Compte fermé après une opération contestée, en attendant que le bureau traite (T11). */
    COMPTE_BLOQUE("/account"),
    /** Une personne invitée a rempli sa fiche : le secrétaire général doit valider (T18). */
    INSCRIPTION_A_VALIDER("/(board)/(tabs)/members");

    private final String route;

    TypeNotification(String route) {
        this.route = route;
    }

    /** Écran que l'application ouvre quand on appuie sur la notification. */
    public String route() {
        return route;
    }

    public String titleKey() {
        return "notification." + name() + ".titre";
    }

    public String bodyKey() {
        return "notification." + name() + ".corps";
    }
}
