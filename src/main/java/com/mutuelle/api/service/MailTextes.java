package com.mutuelle.api.service;

import com.mutuelle.api.entity.Membre;

import java.util.Map;

/**
 * Les courriels que l'application sait écrire : modèle, objet et textes de chacun.
 *
 * <p>{@link MailService} sait composer et envoyer, mais pas <i>quoi</i> : il faut lui passer le
 * nom du modèle, la clé de l'objet, la correspondance entre les variables du modèle et les clés
 * du catalogue, puis les valeurs à insérer. Écrire tout cela dans les services métier les
 * noierait sous la mise en page, et rien ne garantirait qu'un courriel ajouté plus tard
 * n'oublie pas le pied de page. Chaque courriel du système est donc décrit ici, une fois.</p>
 *
 * <p>Les textes eux-mêmes restent dans {@code i18n/messages.properties} : on change une
 * formulation, ou on traduit, sans toucher au Java.</p>
 */
public final class MailTextes {

    private MailTextes() {
    }

    /** Variables communes à tous les modèles. */
    private static final String PIED = "mail.pied";

    /** Code de vérification d'une adresse courriel (tâche T9). */
    public static boolean codeDeVerification(MailService mails, Membre membre, String code) {
        return mails.envoyer(membre.getCouriel(), membre.getLanguePreferee(),
                "code-verification", "mail.code.objet",
                Map.of("titre", "mail.code.titre",
                        "bonjour", "mail.code.bonjour",
                        "explication", "mail.code.explication",
                        "duree", "mail.code.duree",
                        "pasVous", "mail.code.pasVous",
                        "pied", PIED),
                valeursDuCode(membre, code));
    }

    /**
     * Code à saisir pour changer son mot de passe en étant connecté (tâche T10).
     *
     * <p>Distinct du courriel d'oubli : celui-ci part d'un geste volontaire dans l'application,
     * et son texte ne doit pas inquiéter la personne qui vient de le demander.</p>
     */
    public static boolean codeDeChangement(MailService mails, Membre membre, String code) {
        return mails.envoyer(membre.getCouriel(), membre.getLanguePreferee(),
                "code-verification", "mail.changementMotDePasse.objet",
                Map.of("titre", "mail.changementMotDePasse.titre",
                        "bonjour", "mail.code.bonjour",
                        "explication", "mail.changementMotDePasse.explication",
                        "duree", "mail.code.duree",
                        "pasVous", "mail.changementMotDePasse.pasVous",
                        "pied", PIED),
                valeursDuCode(membre, code));
    }

    /**
     * Code à saisir pour retrouver un mot de passe oublié (tâche T10).
     *
     * <p>Celui-ci peut avoir été déclenché par quelqu'un d'autre, qui a tapé l'adresse dans
     * l'écran « mot de passe oublié ». Son texte le dit, et rappelle que sans le code personne
     * ne peut rien faire du compte.</p>
     */
    public static boolean codeDOubli(MailService mails, Membre membre, String code) {
        return mails.envoyer(membre.getCouriel(), membre.getLanguePreferee(),
                "code-verification", "mail.oubliMotDePasse.objet",
                Map.of("titre", "mail.oubliMotDePasse.titre",
                        "bonjour", "mail.code.bonjour",
                        "explication", "mail.oubliMotDePasse.explication",
                        "duree", "mail.code.duree",
                        "pasVous", "mail.oubliMotDePasse.pasVous",
                        "pied", PIED),
                valeursDuCode(membre, code));
    }

    /**
     * Code à saisir pour confirmer une opération sensible — retrait, prêt, aide, validation
     * d'une sortie (tâche T11).
     *
     * <p>Celui-ci arrive <b>avant</b> que l'argent bouge : c'est tout son intérêt. Son texte le
     * dit, pour que la personne comprenne qu'ignorer le message suffit à bloquer l'opération.</p>
     */
    public static boolean codeDOperation(MailService mails, Membre membre, String code) {
        return mails.envoyer(membre.getCouriel(), membre.getLanguePreferee(),
                "code-verification", "mail.operation.objet",
                Map.of("titre", "mail.operation.titre",
                        "bonjour", "mail.code.bonjour",
                        "explication", "mail.operation.explication",
                        "duree", "mail.code.duree",
                        "pasVous", "mail.operation.pasVous",
                        "pied", PIED),
                valeursDuCode(membre, code));
    }

    /**
     * Avertissement envoyé <b>après</b> un changement de mot de passe réussi (tâche T10).
     *
     * <p>C'est le seul moyen qu'a le titulaire d'apprendre qu'on a pris la main sur son compte :
     * celui qui change un mot de passe volé n'enverra évidemment pas d'avertissement lui-même.
     * Il part donc toujours, y compris quand le changement vient du titulaire.</p>
     */
    public static boolean motDePasseChange(MailService mails, Membre membre, String quand) {
        return mails.envoyer(membre.getCouriel(), membre.getLanguePreferee(),
                "avis-securite", "mail.motDePasseChange.objet",
                Map.of("titre", "mail.motDePasseChange.titre",
                        "bonjour", "mail.code.bonjour",
                        "explication", "mail.motDePasseChange.explication",
                        "detail", "mail.motDePasseChange.detail",
                        "pasVous", "mail.motDePasseChange.pasVous",
                        "pied", PIED),
                Map.of("prenom", prenomDe(membre), "quand", quand));
    }

    /**
     * Reçu d'une opération, avec le lien « Ce n'est pas moi » (tâche T11).
     *
     * <p>Les codes exigés avant l'opération ne valent que si la personne est prévenue de ce qui
     * s'est passé sur son compte : c'est son seul moyen d'apprendre qu'une opération est passée
     * sans elle. Le reçu part donc après chaque opération, y compris celles qu'elle vient de
     * demander — la très grande majorité.</p>
     */
    public static boolean recuOperation(MailService mails, Membre membre, String libelle,
                                        java.math.BigDecimal montant, String lien) {
        Map<String, Object> valeurs = new java.util.HashMap<>();
        valeurs.put("prenom", prenomDe(membre));
        valeurs.put("operation", libelle == null ? "" : libelle);
        valeurs.put("montant", montant == null ? java.math.BigDecimal.ZERO : montant);
        valeurs.put("heures", OperationReceiptService.VALIDITE.toHours());
        valeurs.put("lien", lien);
        return mails.envoyer(membre.getCouriel(), membre.getLanguePreferee(),
                "recu-operation", "mail.recu.objet",
                Map.of("titre", "mail.recu.titre",
                        "bonjour", "mail.code.bonjour",
                        "explication", "mail.recu.explication",
                        "detail", "mail.recu.detail",
                        "siCestVous", "mail.recu.siCestVous",
                        "bouton", "mail.recu.bouton",
                        "duree", "mail.recu.duree",
                        "pied", PIED),
                valeurs);
    }

    /**
     * Invitation à s'inscrire, envoyée par le secrétaire général (tâche T18).
     *
     * <p>Le seul courriel adressé à quelqu'un qui n'est pas membre, et qui ne peut donc pas avoir
     * d'adresse confirmée : c'est précisément ce qu'on lui propose de devenir. Le garde-fou des
     * destinataires autorisés reste la protection pendant les essais.</p>
     *
     * @param lien adresse complète du formulaire, jeton compris
     */
    public static boolean invitationInscription(MailService mails, String courriel, String lien, long jours) {
        Map<String, Object> valeurs = new java.util.HashMap<>();
        valeurs.put("lien", lien);
        valeurs.put("jours", jours);
        return mails.envoyer(courriel, "fr",
                "invitation-inscription", "mail.invitation.objet",
                Map.of("titre", "mail.invitation.titre",
                        "bonjour", "mail.invitation.bonjour",
                        "explication", "mail.invitation.explication",
                        "bouton", "mail.invitation.bouton",
                        "duree", "mail.invitation.duree",
                        "pasVous", "mail.invitation.pasVous",
                        "pied", PIED),
                valeurs);
    }

    private static Map<String, Object> valeursDuCode(Membre membre, String code) {
        return Map.of("prenom", prenomDe(membre),
                "minutes", OneTimeCodeService.VALIDITE.toMinutes(),
                "code", code);
    }

    /** Le prénom si on l'a, le nom sinon : « Bonjour , » ferait négligé. */
    private static String prenomDe(Membre membre) {
        String prenom = membre.getPrenom();
        return prenom == null || prenom.isBlank() ? membre.getNom() : prenom;
    }
}
