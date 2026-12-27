package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages de l'envoi des notifications sur les téléphones (tâche T8).
 *
 * @param credentialsJson contenu du fichier de clé du compte de service Firebase, en JSON.
 *                        Vide, aucune notification n'est envoyée : le serveur ne saurait
 *                        pas à qui s'adresser. Tout le reste — enregistrement, centre de
 *                        notifications, préférences — fonctionne quand même, de sorte que
 *                        l'application peut être écrite et essayée avant que le projet
 *                        Firebase n'existe.
 */
@ConfigurationProperties(prefix = "push")
public record PushProperties(String credentialsJson) {

    public boolean configured() {
        return credentialsJson != null && !credentialsJson.isBlank();
    }
}
