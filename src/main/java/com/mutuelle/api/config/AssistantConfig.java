package com.mutuelle.api.config;

import com.mutuelle.api.service.AbsentAssistantClient;
import com.mutuelle.api.service.AssistantClient;
import com.mutuelle.api.service.GeminiAssistantClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Choisit le fournisseur de l'assistant (tâche T14).
 *
 * <p>Même procédé que pour l'envoi des courriels (tâche T9) : <b>sans clé, l'application démarre
 * et fonctionne</b>, l'assistant servant simplement son message de repli. C'est ce qui permet
 * d'écrire et d'essayer l'écran de discussion sans attendre qu'un compte soit créé, et c'est
 * aussi ce qui évite qu'un serveur refuse de se lancer un soir de démonstration parce qu'une clé
 * a expiré.</p>
 */
@Configuration
@Slf4j
public class AssistantConfig {

    @Bean
    public AssistantClient assistantClient(AssistantProperties properties) {
        String fournisseur = properties.provider() == null ? "" : properties.provider().trim().toLowerCase();
        boolean cleFournie = properties.apiKey() != null && !properties.apiKey().isBlank();

        if ("absent".equals(fournisseur) || !cleFournie) {
            if (!cleFournie && !"absent".equals(fournisseur)) {
                log.warn("[ASSISTANT] Aucune cle ({}) : l'assistant repondra son message de repli.",
                        "ASSISTANT_API_KEY");
            }
            return new AbsentAssistantClient();
        }
        if (!"gemini".equals(fournisseur)) {
            // Un nom inconnu est une faute de configuration, pas une raison de refuser de
            // démarrer : on le dit clairement et on se passe de l'assistant.
            log.error("[ASSISTANT] Fournisseur « {} » inconnu : l'assistant est desactive.", fournisseur);
            return new AbsentAssistantClient();
        }
        log.info("[ASSISTANT] Fournisseur gemini, modele {}", properties.model());
        return new GeminiAssistantClient(properties);
    }
}
