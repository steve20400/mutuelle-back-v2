package com.mutuelle.api.entity;

/**
 * Les actes consignés au journal des opérations (tâche T13).
 *
 * <p>Le journal répond à une question que le logiciel reçu laissait sans réponse : <b>qui a fait
 * quoi ?</b> Le président et le commissaire aux comptes n'avaient aucun moyen de contrôler le
 * bureau autrement qu'en croyant sur parole — ce qui, dans une structure qui manie l'argent de
 * soixante et une personnes, est précisément ce qu'un commissaire aux comptes est là pour ne pas
 * faire.</p>
 *
 * <p>Le nom ne change jamais une fois publié : il est écrit en base, et les lignes d'hier doivent
 * rester lisibles.</p>
 */
public enum ActionJournal {

    // --- Entrées d'argent ----------------------------------------------------
    /** Un membre a demandé un versement (inscription, solidarité, épargne). */
    VERSEMENT_DEMANDE,
    /** Le trésorier a validé un versement. */
    VERSEMENT_ACCEPTE,
    /** Le trésorier a refusé un versement, avec motif. */
    VERSEMENT_REFUSE,
    /** Le membre a annulé sa propre déclaration, avant validation (tâche T15). */
    VERSEMENT_ANNULE,

    // --- Sorties d'argent ----------------------------------------------------
    /** Un membre a demandé un retrait, un emprunt ou une aide. */
    SORTIE_DEMANDEE,
    /** Premier niveau : le secrétaire général a accepté. */
    SORTIE_ACCEPTEE_PAR_SG,
    /** Premier niveau : le secrétaire général a refusé. */
    SORTIE_REFUSEE_PAR_SG,
    /** Second niveau : le trésorier a accepté, l'argent peut sortir. */
    SORTIE_ACCEPTEE_PAR_TRESORIER,
    /** Second niveau : le trésorier a refusé. */
    SORTIE_REFUSEE_PAR_TRESORIER,
    /** Le membre a confirmé avoir reçu l'argent. */
    SORTIE_RECUE_PAR_MEMBRE,
    /** Le membre a annulé sa propre demande, avant toute validation (tâche T15). */
    SORTIE_ANNULEE,
    /** Un emprunt a été accordé. */
    PRET_ACCORDE,
    /** Une pénalité de retard a été appliquée à un emprunt. */
    PENALITE_APPLIQUEE,

    // --- Remboursements ------------------------------------------------------
    /** Un membre a demandé à rembourser une partie de son emprunt. */
    REMBOURSEMENT_DEMANDE,
    /** Le trésorier a validé un remboursement. */
    REMBOURSEMENT_VALIDE,
    /** Le trésorier a refusé un remboursement. */
    REMBOURSEMENT_REFUSE,

    // --- Administration de la mutuelle ---------------------------------------
    /** Le secrétaire général a envoyé une invitation à s'inscrire (tâche T18). */
    MEMBRE_INVITE,
    /** La personne invitée a rempli sa fiche ; elle n'a pas encore de compte (tâche T18). */
    INVITATION_REMPLIE,
    /** Le secrétaire général a validé une fiche : le compte est créé (tâche T18). */
    INVITATION_VALIDEE,
    /** Le secrétaire général a refusé une fiche, avec motif (tâche T18). */
    INVITATION_REFUSEE,
    /** Le secrétaire général a créé un compte membre. */
    MEMBRE_CREE,
    /** Une fiche de membre a été modifiée. */
    MEMBRE_MODIFIE,
    /** Les paramètres généraux ont changé ; l'ancienne et la nouvelle valeur sont en détail. */
    PARAMETRES_MODIFIES,
    /** Un exercice a été ouvert. */
    EXERCICE_OUVERT,
    /** Un exercice a été clôturé. */
    EXERCICE_CLOTURE,

    // --- Actions du bureau sur le compte d'un membre --------------------------
    /**
     * Le secrétaire général a attribué un mot de passe provisoire (tâche T10). C'est la seule
     * affaire de mot de passe qui figure au journal général : ce n'est plus la vie privée d'un
     * titulaire, c'est l'action d'un membre du bureau sur le compte d'un autre. Le mot de passe
     * lui-même n'y figure évidemment pas.
     */
    MOT_DE_PASSE_REINITIALISE_PAR_LE_BUREAU,
    /** Un membre a déclaré ne pas être à l'origine d'une opération (tâche T11). */
    /** Paiement demande a un operateur de telephonie (tache T16). La somme n'a pas encore bouge. */
    PAIEMENT_DEMANDE,
    /** L'operateur confirme le paiement : c'est la seule confirmation qui autorise a crediter. */
    PAIEMENT_ABOUTI,
    /** Refuse par l'operateur ou par le membre — code faux, solde insuffisant, refus. */
    PAIEMENT_ECHOUE,
    /** Aucune reponse au terme du delai. Different d'un refus : nous ne savons pas. */
    PAIEMENT_EXPIRE,
    /** Appel recu sur une adresse de rappel sans jeton valable : on n'y donne pas suite. */
    PAIEMENT_RAPPEL_REFUSE,

    OPERATION_CONTESTEE,
    /** Un compte a été bloqué à la suite d'une contestation (tâche T11). */
    COMPTE_BLOQUE,
    /** Le trésorier ou le président a rouvert un compte bloqué (tâche T11). */
    COMPTE_DEBLOQUE
}
