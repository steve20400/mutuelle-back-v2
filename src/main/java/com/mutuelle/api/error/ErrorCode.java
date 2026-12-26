package com.mutuelle.api.error;

import org.springframework.http.HttpStatus;

/**
 * Catalogue des erreurs renvoyées par l'API (tâche T0).
 *
 * <p>Chaque erreur porte un code stable, que les clients comparent pour décider quoi
 * afficher, un statut HTTP et un modèle de message en français. Le modèle peut contenir
 * des repères {@code {nom}} remplacés par les paramètres de l'exception : c'est ce
 * mécanisme qui permet au mobile de réécrire le message dans sa propre langue à partir
 * du seul code et des paramètres, sans analyser le texte.</p>
 *
 * <p>Le code ne change jamais une fois publié : c'est lui qui est écrit dans les
 * fichiers de messages du mobile. Le texte français, lui, peut être retouché.</p>
 */
public enum ErrorCode {

    // -------------------------------------------------------------------------
    // Droits d'accès
    // -------------------------------------------------------------------------
    /** Jeton valide, mais le compte agit pour un autre membre que lui-même. */
    FORBIDDEN_NOT_OWNER(HttpStatus.FORBIDDEN, "Cette opération ne concerne pas votre compte."),
    /** Jeton absent, expiré ou falsifié. */
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Votre session a expiré. Reconnectez-vous."),
    /** Identifiant ou mot de passe incorrect à la connexion. */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Identifiant ou mot de passe incorrect."),
    /** Jeton valide mais rôle insuffisant pour la route demandée. */
    FORBIDDEN_ROLE(HttpStatus.FORBIDDEN, "Votre rôle ne permet pas cette opération."),

    // -------------------------------------------------------------------------
    // Montants
    // -------------------------------------------------------------------------
    AMOUNT_TOO_LOW(HttpStatus.BAD_REQUEST, "Le montant doit être supérieur à {min} FCFA."),
    AMOUNT_TOO_HIGH(HttpStatus.BAD_REQUEST, "Le montant dépasse {max} FCFA."),
    AMOUNT_MISMATCH(HttpStatus.BAD_REQUEST, "Le montant attendu est exactement {expected} FCFA."),
    INSUFFICIENT_SAVINGS(HttpStatus.BAD_REQUEST, "Votre épargne disponible est de {available} FCFA."),
    INSUFFICIENT_FUNDS(HttpStatus.CONFLICT, "Fonds insuffisants en caisse : {required} FCFA demandés, {available} FCFA disponibles. Réessayez plus tard ou contactez le bureau."),

    // -------------------------------------------------------------------------
    // Éligibilité
    // -------------------------------------------------------------------------
    LOAN_NOT_ELIGIBLE(HttpStatus.BAD_REQUEST, "Emprunt impossible : {reason}"),
    AID_NOT_ELIGIBLE(HttpStatus.BAD_REQUEST, "Demande d'aide impossible : {reason}"),

    // -------------------------------------------------------------------------
    // États : une opération déjà traitée, ou traitée dans le mauvais ordre
    // -------------------------------------------------------------------------
    /** Deux validations simultanées : une seule aboutit, les autres reçoivent ce code. */
    OPERATION_ALREADY_PROCESSED(HttpStatus.CONFLICT, "Cette opération vient d'être traitée par quelqu'un d'autre."),
    INVALID_STATUS(HttpStatus.CONFLICT, "Opération impossible dans l'état « {status} »."),
    REGISTRATION_ALREADY_SETTLED(HttpStatus.CONFLICT, "L'inscription de ce membre est déjà soldée."),
    LOAN_ALREADY_REPAID(HttpStatus.CONFLICT, "Cet emprunt est déjà remboursé."),
    LOAN_NOT_DUE(HttpStatus.CONFLICT, "Cet emprunt arrive à échéance le {dueDate} : la pénalité ne s'applique pas encore."),
    /** Un emprunt est versé dès la validation du trésorier : le membre n'a rien à confirmer. */
    CONFIRMATION_NOT_REQUIRED(HttpStatus.CONFLICT, "Cette demande n'a pas besoin d'être confirmée."),

    // -------------------------------------------------------------------------
    // Exercices
    // -------------------------------------------------------------------------
    NO_FISCAL_YEAR(HttpStatus.CONFLICT, "Aucun exercice en cours. Opération impossible."),
    FISCAL_YEAR_ALREADY_OPEN(HttpStatus.CONFLICT, "Un exercice est déjà en cours."),
    /**
     * Ouverture d'un exercice bloquée par des emprunts en cours. Le secrétaire général
     * peut passer outre ({@code force}), d'où un code distinct de la clôture.
     * Le texte conserve « non remboursés » : l'écran de gestion du mobile le reconnaît
     * encore au message, en attendant de passer au code (tâche T0, partie mobile).
     */
    FISCAL_YEAR_HAS_ACTIVE_LOANS(HttpStatus.CONFLICT, "Des emprunts sont encore non remboursés."),
    /** Clôture bloquée par des emprunts en cours. Aucun passage en force possible. */
    FISCAL_YEAR_CLOSE_HAS_ACTIVE_LOANS(HttpStatus.CONFLICT, "Impossible de clôturer l'exercice : des prêts sont en cours."),
    NO_MEMBERS(HttpStatus.CONFLICT, "Aucun membre n'est enregistré dans la mutuelle."),
    NO_ACTIVE_MEMBERS(HttpStatus.CONFLICT, "Aucun membre actif pour répartir les renflouements d'inscription et de solidarité."),
    SETTINGS_NOT_INITIALIZED(HttpStatus.CONFLICT, "Les paramètres généraux n'ont pas encore été enregistrés."),

    // -------------------------------------------------------------------------
    // Comptes et mots de passe
    // -------------------------------------------------------------------------
    EMAIL_ALREADY_USED(HttpStatus.CONFLICT, "L'adresse {email} est déjà utilisée par un autre membre."),
    AID_TYPE_ALREADY_USED(HttpStatus.CONFLICT, "Un type d'aide « {type} » existe déjà."),
    WRONG_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "Le mot de passe actuel est incorrect."),
    PASSWORD_REQUIRED(HttpStatus.BAD_REQUEST, "Le mot de passe est obligatoire."),
    PASSWORD_EMPTY(HttpStatus.BAD_REQUEST, "Le nouveau mot de passe ne peut pas être vide."),
    /** Réservé à la tâche T4 (code secret vérifié par le serveur). */
    PIN_INVALID(HttpStatus.BAD_REQUEST, "Code secret incorrect."),
    /** Réservé à la tâche T7 (verrouillage après plusieurs échecs). */
    ACCOUNT_LOCKED(HttpStatus.LOCKED, "Compte verrouillé. Réessayez dans {minutes} minutes."),

    // -------------------------------------------------------------------------
    // Ressources introuvables
    // -------------------------------------------------------------------------
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "Ce membre n'existe pas."),
    POSITION_NOT_FOUND(HttpStatus.NOT_FOUND, "Ce poste n'existe pas."),
    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Ce versement n'existe pas."),
    DISBURSEMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Cette demande n'existe pas."),
    LOAN_NOT_FOUND(HttpStatus.NOT_FOUND, "Cet emprunt n'existe pas."),
    REPAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Ce remboursement n'existe pas."),
    AID_TYPE_NOT_FOUND(HttpStatus.NOT_FOUND, "Ce type d'aide n'existe pas."),
    POSITION_VACANT(HttpStatus.NOT_FOUND, "Aucun membre n'occupe ce poste."),

    // -------------------------------------------------------------------------
    // Erreurs de forme et filet de sécurité
    // -------------------------------------------------------------------------
    /** Un ou plusieurs champs du corps sont invalides : le détail est dans {@code errors}. */
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Certains champs sont incorrects."),
    /** Corps illisible : JSON mal formé, ou montant qui n'est pas un nombre. */
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "La demande est mal formée."),
    /** Règle métier pas encore dotée de son propre code : le message d'origine est conservé. */
    BUSINESS_RULE_VIOLATED(HttpStatus.BAD_REQUEST, "Opération impossible."),
    /** Toute erreur imprévue. Le détail reste dans les journaux du serveur. */
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Le serveur a rencontré un problème. Réessayez plus tard.");

    private final HttpStatus status;
    private final String messageTemplate;

    ErrorCode(HttpStatus status, String messageTemplate) {
        this.status = status;
        this.messageTemplate = messageTemplate;
    }

    public HttpStatus status() {
        return status;
    }

    public String messageTemplate() {
        return messageTemplate;
    }
}
