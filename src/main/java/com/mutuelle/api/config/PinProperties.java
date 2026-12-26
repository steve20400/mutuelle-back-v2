package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages du code secret exigé avant une opération d'argent (tâche T5).
 *
 * @param required false conserve le comportement actuel : les routes d'argent restent
 *                 accessibles sans preuve de code. Il le faut tant que l'application
 *                 n'envoie pas encore l'en-tête {@code X-Pin-Token} (partie mobile de la
 *                 tâche T4), faute de quoi plus aucune demande ne passerait.
 */
@ConfigurationProperties(prefix = "security.pin")
public record PinProperties(boolean required) {
}
