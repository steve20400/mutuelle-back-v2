package com.mutuelle.api.service;

import com.mutuelle.api.config.AssistantProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * L'assistant adossé à Google Gemini (tâche T14).
 *
 * <p>Le client HTTP du JDK, comme pour le contrôle anti-robot (tâche T7) et l'envoi des courriels
 * (tâche T9) : une dépendance de moins à auditer, et l'appel tient en une requête.</p>
 *
 * <p><b>Le modèle ne répond jamais en texte libre.</b> On lui impose une réponse en JSON selon un
 * schéma à deux champs, dont l'écran à ouvrir, <b>choisi dans une liste fermée</b> qu'on lui
 * fournit. C'est la pièce maîtresse de la tâche : un modèle de langage ne connaît pas notre
 * application et invente des boutons si on le laisse faire. Ici, il ne peut pas désigner un écran
 * qui n'existe pas — et la réponse est de toute façon revérifiée par {@code AssistantService}.</p>
 *
 * <p>La température est basse : on ne cherche aucune créativité, seulement la bonne page du
 * fichier de connaissances.</p>
 */
public class GeminiAssistantClient implements AssistantClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiAssistantClient.class);

    private static final String ADRESSE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";

    private final AssistantProperties properties;
    private final HttpClient http;
    private final JsonParser json = JsonParserFactory.getJsonParser();

    public GeminiAssistantClient(AssistantProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public Optional<Reponse> repondre(String consignes, List<Tour> conversation, List<String> ecransPossibles) {
        String corps = corpsDeLaDemande(consignes, conversation, ecransPossibles);
        HttpRequest requete = HttpRequest.newBuilder(URI.create(ADRESSE.formatted(properties.model())))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", properties.apiKey())
                .timeout(properties.timeout())
                .POST(HttpRequest.BodyPublishers.ofString(corps, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 != 2) {
                // Quota dépassé, clé refusée, modèle inconnu : l'appelant servira son repli.
                log.warn("[ASSISTANT] Gemini a repondu {} : {}", reponse.statusCode(),
                        extrait(reponse.body()));
                return Optional.empty();
            }
            return lire(reponse.body());
        } catch (java.io.IOException e) {
            log.warn("[ASSISTANT] Gemini injoignable : {}", e.getMessage());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    /**
     * Le corps de la demande, écrit à la main. Seuls les textes y sont échappés : la structure,
     * elle, est fixe, et une bibliothèque de sérialisation de plus ne protégerait de rien.
     */
    private String corpsDeLaDemande(String consignes, List<Tour> conversation, List<String> ecrans) {
        StringBuilder corps = new StringBuilder(2048);
        corps.append("{\"systemInstruction\":{\"parts\":[{\"text\":\"")
                .append(echapper(consignes)).append("\"}]},\"contents\":[");
        for (int i = 0; i < conversation.size(); i++) {
            Tour tour = conversation.get(i);
            if (i > 0) {
                corps.append(',');
            }
            corps.append("{\"role\":\"").append(echapper(tour.role()))
                    .append("\",\"parts\":[{\"text\":\"").append(echapper(tour.texte())).append("\"}]}");
        }
        corps.append("],\"generationConfig\":{\"temperature\":0.2,\"maxOutputTokens\":800,")
                .append("\"responseMimeType\":\"application/json\",\"responseSchema\":")
                .append("{\"type\":\"OBJECT\",\"properties\":{\"answer\":{\"type\":\"STRING\"},")
                .append("\"route\":{\"type\":\"STRING\",\"enum\":[");
        for (int i = 0; i < ecrans.size(); i++) {
            if (i > 0) {
                corps.append(',');
            }
            corps.append('"').append(echapper(ecrans.get(i))).append('"');
        }
        corps.append("]}},\"required\":[\"answer\"]}}}");
        return corps.toString();
    }

    /**
     * Extrait la réponse : le texte du premier candidat, qui contient lui-même le JSON des deux
     * champs demandés. Le lecteur de JSON de Spring Boot suffit — il n'y a ni dépendance à
     * ajouter, ni échappement à défaire à la main, ce qu'une expression régulière imposerait
     * sur un texte rédigé par un modèle.
     */
    @SuppressWarnings("unchecked")
    private Optional<Reponse> lire(String corps) {
        try {
            Map<String, Object> racine = json.parseMap(corps);
            List<Object> candidats = (List<Object>) racine.get("candidates");
            if (candidats == null || candidats.isEmpty()) {
                log.warn("[ASSISTANT] Reponse sans candidat : {}", extrait(corps));
                return Optional.empty();
            }
            Map<String, Object> contenu = (Map<String, Object>) ((Map<String, Object>) candidats.get(0)).get("content");
            List<Object> parties = contenu == null ? null : (List<Object>) contenu.get("parts");
            if (parties == null || parties.isEmpty()) {
                log.warn("[ASSISTANT] Reponse sans texte : {}", extrait(corps));
                return Optional.empty();
            }
            String texte = String.valueOf(((Map<String, Object>) parties.get(0)).get("text"));
            Map<String, Object> reponse = json.parseMap(texte);
            Object ecran = reponse.get("route");
            return Optional.of(new Reponse(String.valueOf(reponse.get("answer")),
                    ecran == null || String.valueOf(ecran).isBlank() ? null : String.valueOf(ecran)));
        } catch (RuntimeException e) {
            log.warn("[ASSISTANT] Reponse illisible : {}", extrait(corps));
            return Optional.empty();
        }
    }

    /** Les journaux ne reçoivent qu'un extrait : la réponse peut être longue. */
    private static String extrait(String corps) {
        if (corps == null) {
            return "";
        }
        return corps.length() > 300 ? corps.substring(0, 300) + "…" : corps;
    }

    private static String echapper(String valeur) {
        StringBuilder sortie = new StringBuilder(valeur.length() + 16);
        for (int i = 0; i < valeur.length(); i++) {
            char c = valeur.charAt(i);
            switch (c) {
                case '"' -> sortie.append("\\\"");
                case '\\' -> sortie.append("\\\\");
                case '\n' -> sortie.append("\\n");
                case '\r' -> sortie.append("\\r");
                case '\t' -> sortie.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sortie.append(String.format("\\u%04x", (int) c));
                    } else {
                        sortie.append(c);
                    }
                }
            }
        }
        return sortie.toString();
    }
}
