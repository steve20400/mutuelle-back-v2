package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglage du code reçu par courriel avant une opération sensible (tâche T11).
 *
 * @param required false conserve le comportement actuel : les opérations sensibles passent
 *                 avec la seule preuve du code secret. Il le faut tant que l'application
 *                 n'envoie pas encore l'en-tête {@code X-Otp-Code}, faute de quoi plus aucun
 *                 retrait, prêt ni aide ne pourrait être demandé. Même activation par étapes
 *                 que pour le jeton (T0) et le code secret (T5).
 */
@ConfigurationProperties(prefix = "security.otp")
public record OtpProperties(boolean required) {
}
