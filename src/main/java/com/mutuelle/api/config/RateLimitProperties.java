package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages de la limitation des tentatives de connexion (tâche T7).
 *
 * @param enabled     false laisse passer toutes les tentatives. Ne sert qu'aux
 *                    vérifications automatiques, qui se connectent des dizaines de fois en
 *                    quelques secondes, et au développement local.
 * @param maxAttempts tentatives autorisées par fenêtre et par adresse d'origine.
 * @param window      durée de la fenêtre.
 */
@ConfigurationProperties(prefix = "security.rate-limit")
public record RateLimitProperties(boolean enabled, int maxAttempts, Duration window) {
}
