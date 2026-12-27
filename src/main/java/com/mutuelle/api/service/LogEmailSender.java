package com.mutuelle.api.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Écrit le courriel dans les journaux au lieu de l'envoyer (tâche T9).
 *
 * <p>Utilisé tant qu'aucune clé Brevo n'est fournie. Le corps est tronqué : un journal n'a
 * pas à conserver le contenu d'un courriel, mais l'objet et le destinataire suffisent à
 * suivre ce qui se serait passé — et en développement, le code de vérification y est
 * lisible, ce qui permet de dérouler le parcours.</p>
 */
public class LogEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LogEmailSender.class);

    @Override
    public boolean send(String to, String subject, String html) {
        log.info("[COURRIEL] (non envoye, Brevo absent) a {} — {}", to, subject);
        return true;
    }
}
