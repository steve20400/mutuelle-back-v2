package com.mutuelle.api.entity;

/**
 * Les événements du journal de sécurité, que <b>seul le titulaire du compte</b> voit (tâche T13).
 *
 * <p>Séparé du journal des opérations, et c'est le point important : les connexions d'une
 * personne et ses changements de mot de passe ne regardent pas le bureau. Les mettre au journal
 * général donnerait au bureau une vue sur la vie privée des comptes, sans aucun rapport avec le
 * contrôle des finances qui justifie l'existence du journal.</p>
 *
 * <p><b>Aucune valeur secrète n'y figure</b> : le journal dit qu'un mot de passe a changé, jamais
 * lequel.</p>
 */
public enum ActionSecurite {

    /** Connexion réussie. */
    CONNEXION,
    /** Mot de passe faux à la connexion. */
    MOT_DE_PASSE_FAUX,
    /** Compte fermé un quart d'heure après cinq mots de passe faux (tâche T7). */
    COMPTE_VERROUILLE,
    /** Le titulaire a changé son mot de passe lui-même (tâche T10). */
    MOT_DE_PASSE_CHANGE,
    /** Le titulaire a retrouvé son mot de passe oublié (tâche T10). */
    MOT_DE_PASSE_REINITIALISE,
    /** Le titulaire a choisi un code secret (tâche T4). */
    CODE_SECRET_CHOISI,
    /** Le titulaire a changé son code secret. */
    CODE_SECRET_CHANGE,
    /** Code secret faux. */
    CODE_SECRET_FAUX,
    /** Adresse courriel confirmée (tâche T9). */
    COURRIEL_CONFIRME
}
