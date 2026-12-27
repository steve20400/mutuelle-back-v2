package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Adresse publique du serveur, pour les liens envoyés par courriel (tâche T11).
 *
 * @param publicUrl adresse publique du serveur, telle qu'elle doit apparaître dans les liens
 *                  envoyés par courriel. Laissée vide, elle est déduite de la demande en cours,
 *                  ce qui suffit en développement et en vérification automatique mais pas
 *                  derrière un répartiteur : le lien pointerait alors vers l'adresse interne.
 */
@ConfigurationProperties(prefix = "app.link")
public record AppProperties(String publicUrl) {
}
