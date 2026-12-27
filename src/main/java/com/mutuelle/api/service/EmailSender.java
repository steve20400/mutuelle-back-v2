package com.mutuelle.api.service;

/**
 * Envoi d'un courriel (tâche T9).
 *
 * <p>Une interface, et deux façons de la remplir : par l'API de Brevo en production, et par
 * les journaux partout ailleurs. Cela permet de dérouler tout le parcours — demander un
 * code, le recevoir, le saisir — en développement et en vérification automatique, sans
 * compte, sans clé, et sans écrire à de vraies personnes.</p>
 */
public interface EmailSender {

    /**
     * @param to      adresse du destinataire
     * @param subject objet
     * @param html    corps, déjà composé à partir du modèle
     * @return vrai si l'envoi a été accepté
     */
    boolean send(String to, String subject, String html);
}
