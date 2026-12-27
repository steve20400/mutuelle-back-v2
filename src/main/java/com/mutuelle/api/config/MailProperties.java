package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Réglages de l'envoi des courriels (tâche T9).
 *
 * @param apiKey             clé de l'API Brevo. Vide, aucun courriel ne part réellement :
 *                           ils sont écrits dans les journaux, ce qui permet d'essayer tout
 *                           le parcours sans compte et sans déranger personne.
 * @param from               adresse d'expédition, déclarée et validée chez Brevo. Un
 *                           expéditeur non validé fait refuser l'envoi.
 * @param fromName           nom affiché à côté de l'adresse.
 * @param allowedRecipients  pendant les essais, seules ces adresses reçoivent quelque chose.
 *                           Une entrée commençant par {@code @} vaut pour tout un domaine.
 *                           Liste vide : aucune restriction, à réserver à la mise en service.
 */
@ConfigurationProperties(prefix = "mail")
public record MailProperties(String apiKey, String from, String fromName, List<String> allowedRecipients) {

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank() && from != null && !from.isBlank();
    }

    /**
     * Peut-on écrire à cette adresse pendant les essais ? Le garde-fou existe parce que 42
     * des 61 vrais membres ont une adresse fictive : un envoi en masse vers des adresses
     * inexistantes ferait rejeter nos courriels et abîmerait la réputation du domaine.
     */
    public boolean allowed(String recipient) {
        if (allowedRecipients == null || allowedRecipients.isEmpty()) {
            return true;
        }
        if (recipient == null || recipient.isBlank()) {
            return false;
        }
        String adresse = recipient.trim().toLowerCase();
        return allowedRecipients.stream()
                .map(entree -> entree.trim().toLowerCase())
                .filter(entree -> !entree.isEmpty())
                .anyMatch(entree -> entree.startsWith("@") ? adresse.endsWith(entree) : adresse.equals(entree));
    }
}
