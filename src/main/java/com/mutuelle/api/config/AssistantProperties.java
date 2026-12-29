package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages de l'assistant qui guide dans l'application (tâche T14).
 *
 * @param provider          fournisseur du modèle de langage : {@code gemini}, ou {@code absent}
 *                          pour s'en passer. Changer de fournisseur revient à écrire une autre
 *                          implémentation de {@code AssistantClient} et à nommer ici laquelle.
 * @param model             nom du modèle. Le « Flash » courant est le moins coûteux, et
 *                          largement suffisant : l'assistant ne fait que relire un fichier de
 *                          connaissances, il n'a rien à inventer.
 * @param apiKey            clé du fournisseur. <b>Jamais dans le code ni dans l'application
 *                          mobile</b> : la clé de la phase de cours était lisible dans l'APK,
 *                          et c'est précisément ce qu'on ne refait pas. Absente, l'assistant
 *                          répond son message de repli et tout le reste continue de marcher.
 * @param maxMessagesPerHour messages tolérés par heure et par compte. L'offre gratuite du
 *                          fournisseur est limitée, et une boucle dans l'application l'épuiserait
 *                          en quelques minutes pour toute la mutuelle.
 * @param timeout           au-delà, on rend la main avec le message de repli : mieux vaut
 *                          répondre « je ne sais pas » que laisser un écran tourner.
 */
@ConfigurationProperties(prefix = "assistant")
public record AssistantProperties(String provider, String model, String apiKey,
                                  int maxMessagesPerHour, Duration timeout) {
}
