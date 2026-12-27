package com.mutuelle.api.service;

import com.mutuelle.api.config.MailProperties;
import com.mutuelle.api.error.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Locale;
import java.util.Map;

/**
 * Compose et envoie un courriel (tâche T9).
 *
 * <p>Les textes viennent du catalogue de messages, comme tout le reste de l'application : on
 * change la formulation d'un courriel sans toucher au Java. Les modèles ne font que les
 * mettre en page — ils ne composent rien eux-mêmes, pour que les apostrophes du français ne
 * passent pas par {@code MessageFormat}.</p>
 *
 * <p><b>Le garde-fou des destinataires</b> : pendant les essais, {@code MAIL_ALLOWED_RECIPIENTS}
 * limite les envois à une liste ou à un domaine. Il existe parce que 42 des 61 vrais membres
 * ont une adresse fictive : un envoi en masse vers des adresses inexistantes ferait rejeter
 * nos courriels et abîmerait durablement la réputation du domaine d'expédition.</p>
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final EmailSender sender;
    private final MailProperties properties;
    private final TemplateEngine templates;
    private final Messages messages;

    public MailService(EmailSender sender, MailProperties properties, TemplateEngine templates,
                       Messages messages) {
        this.sender = sender;
        this.properties = properties;
        this.templates = templates;
        this.messages = messages;
    }

    /**
     * @param modele  nom du fichier de {@code templates/mail/}, sans extension
     * @param cles    textes à composer : nom de la variable du modèle vers clé du catalogue
     * @param valeurs valeurs insérées dans ces textes, et variables brutes du modèle
     * @return vrai si l'envoi a été accepté
     */
    public boolean envoyer(String destinataire, String langue, String modele, String cleObjet,
                           Map<String, String> cles, Map<String, Object> valeurs) {
        if (!properties.allowed(destinataire)) {
            log.warn("[COURRIEL] {} hors de la liste des destinataires autorises : rien n'est envoye",
                    destinataire);
            return false;
        }
        Locale locale = Locale.forLanguageTag(langue == null || langue.isBlank() ? "fr" : langue);

        Context contexte = new Context(locale);
        contexte.setVariable("langue", locale.getLanguage());
        valeurs.forEach(contexte::setVariable);
        cles.forEach((variable, cle) -> contexte.setVariable(variable, messages.text(cle, valeurs, locale)));

        String html;
        try {
            html = templates.process("mail/" + modele, contexte);
        } catch (Exception e) {
            // Un modèle cassé ne doit pas faire échouer l'opération qui a déclenché le
            // courriel : la personne verrait sa demande refusée pour une faute de mise en page.
            log.error("[COURRIEL] Modele {} illisible", modele, e);
            return false;
        }
        return sender.send(destinataire, messages.text(cleObjet, valeurs, locale), html);
    }
}
