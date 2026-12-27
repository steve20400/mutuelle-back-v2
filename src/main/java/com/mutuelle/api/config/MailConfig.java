package com.mutuelle.api.config;

import com.mutuelle.api.service.BrevoEmailSender;
import com.mutuelle.api.service.EmailSender;
import com.mutuelle.api.service.LogEmailSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Choisit la façon d'envoyer les courriels (tâche T9).
 *
 * <p>Avec une clé Brevo : l'API. Sans : les journaux. Le reste de l'application ne connaît
 * que l'interface, et le parcours complet — demander un code, le recevoir, le saisir — se
 * déroule donc à l'identique dans les deux cas.</p>
 */
@Configuration
public class MailConfig {

    private static final Logger log = LoggerFactory.getLogger(MailConfig.class);

    @Bean
    public EmailSender emailSender(MailProperties properties) {
        if (properties.configured()) {
            log.info("[COURRIEL] Brevo configure, expediteur {}", properties.from());
            return new BrevoEmailSender(properties);
        }
        log.warn("[COURRIEL] Aucune cle Brevo : les courriels seront seulement journalises. "
                + "Renseigner MAIL_API_KEY et MAIL_FROM pour les envoyer.");
        return new LogEmailSender();
    }
}
