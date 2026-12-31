package com.mutuelle.api.error;

import org.springframework.http.HttpStatus;

/**
 * Catalogue des erreurs renvoyées par l'API (tâche T0).
 *
 * <p>Chaque erreur porte un code stable, que les clients comparent pour décider quoi
 * afficher, et un statut HTTP. <b>Le texte, lui, n'est pas ici</b> : depuis la tâche T1 il
 * vit dans {@code src/main/resources/i18n/messages.properties}, sous la clé
 * {@code error.<CODE>}, et c'est {@link Messages} qui le compose. Changer un message
 * ne demande donc plus de toucher au code Java, et la traduction anglaise (tâche T2) se
 * fera en ajoutant un fichier à côté.</p>
 *
 * <p>Le code ne change jamais une fois publié : c'est lui qui est écrit dans les
 * fichiers de messages du mobile. Le texte français, lui, peut être retouché.</p>
 *
 * <p>Un code sans clé dans le fichier de messages fait échouer la vérification
 * automatique : les deux listes ne peuvent pas diverger en silence.</p>
 */
public enum ErrorCode {

    // -------------------------------------------------------------------------
    // Droits d'accès
    // -------------------------------------------------------------------------
    /** Jeton valide, mais le compte agit pour un autre membre que lui-même. */
    FORBIDDEN_NOT_OWNER(HttpStatus.FORBIDDEN),
    /** Jeton absent, expiré ou falsifié. */
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    /**
     * Session fermée parce que le mot de passe du compte a changé depuis (tâche T10). Distinct
     * de {@link #UNAUTHENTICATED} : l'application doit renvoyer à l'écran de connexion plutôt
     * que tenter un renouvellement, qui serait refusé pour la même raison.
     */
    SESSION_REVOKED(HttpStatus.UNAUTHORIZED),
    /** Identifiant ou mot de passe incorrect à la connexion. */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    /** Jeton valide mais rôle insuffisant pour la route demandée. */
    FORBIDDEN_ROLE(HttpStatus.FORBIDDEN),

    // -------------------------------------------------------------------------
    // Montants
    // -------------------------------------------------------------------------
    AMOUNT_TOO_LOW(HttpStatus.BAD_REQUEST),
    AMOUNT_TOO_HIGH(HttpStatus.BAD_REQUEST),
    AMOUNT_MISMATCH(HttpStatus.BAD_REQUEST),
    INSUFFICIENT_SAVINGS(HttpStatus.BAD_REQUEST),
    INSUFFICIENT_FUNDS(HttpStatus.CONFLICT),

    // -------------------------------------------------------------------------
    // Éligibilité
    // -------------------------------------------------------------------------
    LOAN_NOT_ELIGIBLE(HttpStatus.BAD_REQUEST),
    AID_NOT_ELIGIBLE(HttpStatus.BAD_REQUEST),

    // -------------------------------------------------------------------------
    // États : une opération déjà traitée, ou traitée dans le mauvais ordre
    // -------------------------------------------------------------------------
    /** Deux validations simultanées : une seule aboutit, les autres reçoivent ce code. */
    OPERATION_ALREADY_PROCESSED(HttpStatus.CONFLICT),
    INVALID_STATUS(HttpStatus.CONFLICT),
    REGISTRATION_ALREADY_SETTLED(HttpStatus.CONFLICT),
    LOAN_ALREADY_REPAID(HttpStatus.CONFLICT),
    LOAN_NOT_DUE(HttpStatus.CONFLICT),
    /** Un emprunt est versé dès la validation du trésorier : le membre n'a rien à confirmer. */
    CONFIRMATION_NOT_REQUIRED(HttpStatus.CONFLICT),

    // -------------------------------------------------------------------------
    // Exercices
    // -------------------------------------------------------------------------
    NO_FISCAL_YEAR(HttpStatus.CONFLICT),
    FISCAL_YEAR_ALREADY_OPEN(HttpStatus.CONFLICT),
    /**
     * Ouverture d'un exercice bloquée par des emprunts en cours. Le secrétaire général
     * peut passer outre ({@code force}), d'où un code distinct de la clôture.
     * Le texte conserve « non remboursés » : l'écran de gestion du mobile le reconnaît
     * encore au message, en attendant de passer au code (tâche T0, partie mobile).
     */
    FISCAL_YEAR_HAS_ACTIVE_LOANS(HttpStatus.CONFLICT),
    /** Clôture bloquée par des emprunts en cours. Aucun passage en force possible. */
    FISCAL_YEAR_CLOSE_HAS_ACTIVE_LOANS(HttpStatus.CONFLICT),
    NO_MEMBERS(HttpStatus.CONFLICT),
    NO_ACTIVE_MEMBERS(HttpStatus.CONFLICT),
    SETTINGS_NOT_INITIALIZED(HttpStatus.CONFLICT),

    // -------------------------------------------------------------------------
    // Comptes et mots de passe
    // -------------------------------------------------------------------------
    EMAIL_ALREADY_USED(HttpStatus.CONFLICT),
    AID_TYPE_ALREADY_USED(HttpStatus.CONFLICT),
    WRONG_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST),
    PASSWORD_REQUIRED(HttpStatus.BAD_REQUEST),
    PASSWORD_EMPTY(HttpStatus.BAD_REQUEST),

    // --- Règles du mot de passe (tâche T10) ----------------------------------
    /** Trop court ; le minimum est dans {@code params}. */
    PASSWORD_TOO_SHORT(HttpStatus.BAD_REQUEST),
    /** Trop long : BCrypt ignore silencieusement ce qui dépasse 72 octets. */
    PASSWORD_TOO_LONG(HttpStatus.BAD_REQUEST),
    /** Figure parmi les dix mille mots de passe les plus courants. */
    PASSWORD_TOO_COMMON(HttpStatus.BAD_REQUEST),
    /** Contient le nom, le prénom ou l'adresse du titulaire. */
    PASSWORD_CONTAINS_NAME(HttpStatus.BAD_REQUEST),
    /** Identique à celui qu'il devait remplacer : le changement n'aurait rien changé. */
    PASSWORD_SAME_AS_OLD(HttpStatus.BAD_REQUEST),
    /** Code secret incorrect (tâche T4). Les essais restants sont dans {@code params}. */
    PIN_INVALID(HttpStatus.BAD_REQUEST),
    /** Cinq essais ratés : le compte refuse le code pendant quinze minutes (tâche T4). */
    PIN_LOCKED(HttpStatus.LOCKED),
    /**
     * Opération d'argent lancée sans avoir saisi le code secret, ou avec une preuve
     * expirée (tâche T5). Le client redemande le code et renvoie la demande.
     */
    PIN_REQUIRED(HttpStatus.UNAUTHORIZED),
    /**
     * Opération sensible : il manque le code reçu par courriel (tâche T11). Distinct de
     * {@link #PIN_REQUIRED} pour que l'application sache lequel des deux demander — le code
     * secret se saisit de mémoire, celui-ci s'attend dans une boîte aux lettres.
     */
    OTP_REQUIRED(HttpStatus.UNAUTHORIZED),
    /** Un code secret existe déjà : il se change, il ne se recrée pas. */
    PIN_ALREADY_SET(HttpStatus.CONFLICT),
    /** Aucun code secret n'a encore été choisi pour ce compte. */
    PIN_NOT_SET(HttpStatus.CONFLICT),
    /** Cinq mots de passe faux de suite : le compte refuse la connexion (tâche T7). */
    ACCOUNT_LOCKED(HttpStatus.LOCKED),
    /**
     * Compte fermé après qu'une opération a été contestée par son titulaire (tâche T11).
     * Distinct de {@link #ACCOUNT_LOCKED}, qui dure un quart d'heure : celui-ci ne se lève
     * que lorsque le bureau a traité l'incident.
     */
    ACCOUNT_BLOCKED(HttpStatus.LOCKED),
    /** Trop de tentatives depuis cette adresse ou sur cet identifiant (tâche T7). */
    TOO_MANY_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS),
    /** La connexion exige la vérification anti-robot, qui n'a pas été fournie (tâche T7). */
    CAPTCHA_REQUIRED(HttpStatus.BAD_REQUEST),
    /** La vérification anti-robot a été refusée par Cloudflare (tâche T7). */
    CAPTCHA_INVALID(HttpStatus.BAD_REQUEST),

    // -------------------------------------------------------------------------
    // Ressources introuvables
    // -------------------------------------------------------------------------
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND),
    POSITION_NOT_FOUND(HttpStatus.NOT_FOUND),
    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    DISBURSEMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    LOAN_NOT_FOUND(HttpStatus.NOT_FOUND),
    REPAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    AID_TYPE_NOT_FOUND(HttpStatus.NOT_FOUND),
    NOTIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND),

    // --- Codes envoyés par courriel (tâche T9) -------------------------------
    /** L'adresse est déjà vérifiée : il n'y a rien à confirmer. */
    EMAIL_ALREADY_VERIFIED(HttpStatus.CONFLICT),
    /** Aucun code n'a été demandé, ou il a déjà servi. */
    CODE_NOT_REQUESTED(HttpStatus.CONFLICT),
    /** Le code a dépassé sa durée de validité. */
    CODE_EXPIRED(HttpStatus.CONFLICT),
    /** Code incorrect ; les essais restants sont dans {@code params}. */
    CODE_INVALID(HttpStatus.BAD_REQUEST),
    /** Trop d'essais sur ce code : il faut en demander un nouveau. */
    CODE_TOO_MANY_ATTEMPTS(HttpStatus.CONFLICT),
    /** Quota horaire de demandes de code atteint ; la fenêtre est dans {@code params} (T10). */
    TOO_MANY_CODE_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
    /**
     * L'adresse du compte n'est pas vérifiée : aucun code ne peut y être envoyé (tâche T10).
     * Le membre passe par le secrétaire général, qui lui donne un mot de passe provisoire.
     */
    EMAIL_NOT_VERIFIED(HttpStatus.CONFLICT),

    // --- Inscription par lien (tâche T18) ------------------------------------
    /** Plus d'adresses invitées en une fois que la limite ; la limite est dans {@code params}. */
    TOO_MANY_INVITATIONS(HttpStatus.BAD_REQUEST),
    /** Le lien d'invitation est inconnu, périmé, ou la fiche a déjà été traitée. */
    INVITATION_NOT_USABLE(HttpStatus.CONFLICT),
    /** Aucune invitation sous cet identifiant. */
    INVITATION_NOT_FOUND(HttpStatus.NOT_FOUND),

    // --- Moyen de paiement (tâche T19) ---------------------------------------
    /** Mobile Money et destinataire des espèces à la fois : les deux ne vont pas ensemble. */
    PAYMENT_METHOD_INCONSISTENT(HttpStatus.BAD_REQUEST),
    /** Paiement en espèces sans dire à qui : c'est précisément ce qu'il faut savoir. */
    CASH_RECIPIENT_REQUIRED(HttpStatus.BAD_REQUEST),

    /** Un maximum passé sous son minimum : tout un type de demande deviendrait impossible. */
    AMOUNT_RANGE_INVALID(HttpStatus.BAD_REQUEST),

    // --- Paiement par un opérateur (tâche T16) -------------------------------
    /** Le moyen de paiement de cette opération n'est pas Mobile Money : rien à demander. */
    PAYMENT_NOT_MOBILE_MONEY(HttpStatus.BAD_REQUEST),
    /** Un paiement est déjà en cours ou abouti pour cette opération : en relancer un ferait payer deux fois. */
    PAYMENT_ALREADY_RUNNING(HttpStatus.CONFLICT),
    /** Paiement d'opérateur inconnu : la référence ne correspond à rien. */
    OPERATOR_PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** L'opérateur n'a pas accepté la demande. Le membre peut recommencer. */
    PAYMENT_REFUSED(HttpStatus.BAD_GATEWAY),
    /** Trop de demandes de paiement en peu de temps : chacune fait sonner le téléphone du membre. */
    PAYMENT_TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
    /** Numéro de téléphone absent ou mal formé : l'opérateur refuserait de toute façon. */
    PAYMENT_PHONE_INVALID(HttpStatus.BAD_REQUEST),

    // --- Compte désactivé (tâche T20) ----------------------------------------
    /**
     * Le compte est désactivé : sa dette de solidarité a atteint le seuil. Le membre peut
     * toujours se connecter et <b>payer</b> — c'est ainsi qu'il sortira de cette situation —
     * mais il ne peut plus rien demander. Il n'est jamais supprimé.
     */
    ACCOUNT_DEACTIVATED(HttpStatus.CONFLICT),
    POSITION_VACANT(HttpStatus.NOT_FOUND),
    /** Adresse inconnue : renvoyée dans la même forme que le reste, et non en page HTML. */
    ROUTE_NOT_FOUND(HttpStatus.NOT_FOUND),

    // -------------------------------------------------------------------------
    // Erreurs de forme et filet de sécurité
    // -------------------------------------------------------------------------
    /** Un ou plusieurs champs du corps sont invalides : le détail est dans {@code errors}. */
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    /** Corps illisible : JSON mal formé. */
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST),
    /**
     * Le montant envoyé n'est pas un nombre : « 2000*5 », « abc », un calcul (tâche T6).
     * Distinct de {@link #MALFORMED_REQUEST} pour que l'application puisse pointer le
     * champ du montant plutôt que d'afficher un message général.
     */
    AMOUNT_INVALID_FORMAT(HttpStatus.BAD_REQUEST),
    /** Règle métier pas encore dotée de son propre code : le message d'origine est conservé. */
    BUSINESS_RULE_VIOLATED(HttpStatus.BAD_REQUEST),
    /** Toute erreur imprévue. Le détail reste dans les journaux du serveur. */
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    /** Clé du texte dans {@code i18n/messages.properties}. */
    public String messageKey() {
        return "error." + name();
    }
}
