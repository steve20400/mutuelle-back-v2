package com.mutuelle.api.service;

import com.mutuelle.api.config.MailProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Envoie les courriels par l'API de Brevo (tâche T9).
 *
 * <p><b>Pourquoi une API et non le SMTP</b> : l'offre gratuite de notre hébergeur bloque les
 * ports SMTP sortants depuis septembre 2025. Le départ de courriels par
 * {@code spring-boot-starter-mail} ne fonctionnerait donc jamais en production, quelle que
 * soit la configuration. Brevo expose une API en HTTPS, qui passe.</p>
 *
 * <p>Le client HTTP du JDK suffit, comme pour le contrôle anti-robot : la demande est un
 * objet JSON simple, et cela évite une dépendance de plus.</p>
 */
public class BrevoEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(BrevoEmailSender.class);

    private static final URI ENVOI = URI.create("https://api.brevo.com/v3/smtp/email");

    private final MailProperties properties;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public BrevoEmailSender(MailProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean send(String to, String subject, String html) {
        String corps = "{"
                + "\"sender\":{\"email\":\"" + escape(properties.from()) + "\","
                + "\"name\":\"" + escape(properties.fromName()) + "\"},"
                + "\"to\":[{\"email\":\"" + escape(to) + "\"}],"
                + "\"subject\":\"" + escape(subject) + "\","
                + "\"htmlContent\":\"" + escape(html) + "\"}";

        HttpRequest request = HttpRequest.newBuilder(ENVOI)
                .header("api-key", properties.apiKey())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(corps, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> reponse = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 == 2) {
                log.info("[COURRIEL] Envoye a {} — {}", to, subject);
                return true;
            }
            // Le corps de la réponse contient la raison : expéditeur non validé, quota du
            // jour atteint, adresse refusée. Utile dans les journaux, jamais pour l'utilisateur.
            log.warn("[COURRIEL] Refuse par Brevo ({}) pour {} : {}", reponse.statusCode(), to,
                    reponse.body() == null ? "" : reponse.body().substring(0, Math.min(200, reponse.body().length())));
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            // Un courriel qui ne part pas ne doit pas faire échouer l'opération qui l'a
            // déclenché : un membre dont la demande est acceptée n'a pas à la voir refusée
            // parce que Brevo est indisponible.
            log.warn("[COURRIEL] Brevo injoignable pour {} : {}", to, e.getMessage());
            return false;
        }
    }

    /** Échappement JSON : les modèles contiennent des guillemets et des retours à la ligne. */
    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
