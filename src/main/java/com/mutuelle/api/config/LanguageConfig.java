package com.mutuelle.api.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.List;
import java.util.Locale;

/**
 * Langue des réponses envoyées aux clients (tâche T2).
 *
 * <p>L'application mobile indique la langue choisie par la personne dans l'en-tête
 * {@code Accept-Language} de chaque demande ; le serveur y répond dans cette langue en
 * puisant dans {@code messages.properties} ou {@code messages_en.properties}.</p>
 *
 * <p>Deux langues seulement sont servies. Un téléphone réglé en allemand ou en espagnol
 * reçoit le français, et non un mélange : c'est le sens de {@code setDefaultLocale} ici et
 * de {@code fallback-to-system-locale=false} dans la configuration. Sans cette classe,
 * Spring accepterait n'importe quelle langue demandée et retomberait sur le fichier par
 * défaut ligne par ligne, ce qui reviendrait au même aujourd'hui mais cesserait d'être
 * vrai dès qu'une traduction serait incomplète.</p>
 *
 * <p>Ajouter l'espagnol, plus tard, se fera en déposant {@code messages_es.properties} et
 * en ajoutant {@code Locale.of("es")} à la liste ci-dessous.</p>
 */
@Configuration
public class LanguageConfig {

    private static final Logger log = LoggerFactory.getLogger(LanguageConfig.class);

    /** Langue utilisée quand la demande n'en réclame aucune, ou en réclame une inconnue. */
    public static final Locale DEFAULT_LANGUAGE = Locale.FRENCH;

    /** Langues réellement traduites, dans l'ordre de préférence. */
    public static final List<Locale> SUPPORTED_LANGUAGES = List.of(Locale.FRENCH, Locale.ENGLISH);

    /**
     * Langue de la machine forcée au français.
     *
     * <p>Sans cela, une demande qui n'annonce aucune langue reçoit celle du système
     * d'exploitation : le conteneur de l'hébergeur étant en anglais, un téléphone muet se
     * voyait répondre en anglais. {@code request.getLocale()} renvoie en effet la langue de
     * la machine quand l'en-tête est absent, et c'est elle que lisent les filtres de
     * sécurité, qui répondent avant que Spring MVC n'ait résolu quoi que ce soit.</p>
     *
     * <p>Le réglage est volontairement global : il vaut aussi pour les messages envoyés hors
     * d'une demande — courriels de rappel, notifications — qui n'ont aucun en-tête à lire.</p>
     */
    @PostConstruct
    void useFrenchWhenNoLanguageIsAsked() {
        Locale machine = Locale.getDefault();
        if (!DEFAULT_LANGUAGE.getLanguage().equals(machine.getLanguage())) {
            log.info("Langue par défaut : {} au lieu de {} (langue de la machine)",
                    DEFAULT_LANGUAGE.getLanguage(), machine);
        }
        // La valeur par défaut GLOBALE, et non la seule catégorie d'affichage : c'est elle
        // que lit request.getLocale() quand l'en-tête est absent.
        Locale.setDefault(DEFAULT_LANGUAGE);
    }

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setSupportedLocales(SUPPORTED_LANGUAGES);
        resolver.setDefaultLocale(DEFAULT_LANGUAGE);
        return resolver;
    }
}
