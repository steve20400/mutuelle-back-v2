package com.mutuelle.api.config;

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

    /** Langue utilisée quand la demande n'en réclame aucune, ou en réclame une inconnue. */
    public static final Locale DEFAULT_LANGUAGE = Locale.FRENCH;

    /** Langues réellement traduites, dans l'ordre de préférence. */
    public static final List<Locale> SUPPORTED_LANGUAGES = List.of(Locale.FRENCH, Locale.ENGLISH);

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setSupportedLocales(SUPPORTED_LANGUAGES);
        resolver.setDefaultLocale(DEFAULT_LANGUAGE);
        return resolver;
    }
}
