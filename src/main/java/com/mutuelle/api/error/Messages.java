package com.mutuelle.api.error;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Compose les textes vus par les utilisateurs (tâche T1).
 *
 * <p>Avant T1, chaque texte était écrit dans l'énumération {@link ErrorCode}, donc dans du
 * code Java : changer un mot demandait de recompiler, et traduire était impossible. Les
 * textes vivent maintenant dans {@code i18n/messages.properties}, sous la clé
 * {@code error.<CODE>}, et cette classe est le seul endroit qui les lit.</p>
 *
 * <p>Le modèle est récupéré <b>tel quel</b>, sans passer par {@code MessageFormat} : en
 * français les apostrophes sont partout, et {@code MessageFormat} leur donne un sens
 * spécial qui ferait disparaître les repères (« L'adresse {email} » perdrait son adresse).
 * La substitution des {@code {nom}} est donc faite ici, et elle reste nommée pour que les
 * clients retrouvent les mêmes clés dans {@code params}.</p>
 */
@Component
public class Messages {

    private static final Logger log = LoggerFactory.getLogger(Messages.class);

    /** Les montants sont écrits à la française : 500 000, et non 500,000 ou 500000.00. */
    private static final NumberFormat AMOUNT_FORMAT = NumberFormat.getNumberInstance(Locale.FRANCE);

    private final MessageSource messageSource;

    public Messages(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    /**
     * Une clé manquante ne doit pas se découvrir devant un utilisateur. Au démarrage, on
     * vérifie que chaque code a son texte ; s'il en manque, l'application refuse de
     * démarrer et dit lesquels.
     */
    @PostConstruct
    void verifyEveryCodeHasAMessage() {
        List<String> missing = new ArrayList<>();
        for (ErrorCode code : ErrorCode.values()) {
            try {
                messageSource.getMessage(code.messageKey(), null, Locale.FRENCH);
            } catch (NoSuchMessageException e) {
                missing.add(code.messageKey());
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException(
                    "Textes absents de i18n/messages.properties : " + String.join(", ", missing));
        }
        log.info("Textes d'erreur chargés : {} codes", ErrorCode.values().length);
    }

    /** Texte de l'erreur dans la langue de la demande, repères remplacés. */
    public String error(ErrorCode code, Map<String, Object> params) {
        return text(code.messageKey(), params);
    }

    /** Nom lisible d'un poste du bureau : « secrétaire général » et non SECRETAIRE_GENERAL. */
    public String position(Enum<?> title) {
        return text("position." + title.name());
    }

    /** Texte sans paramètre : {@code messages.text("success.passwordChanged")}. */
    public String text(String key) {
        return text(key, Map.of());
    }

    /** N'importe quel texte du catalogue, repères remplacés. */
    public String text(String key, Map<String, Object> params) {
        return text(key, params, LocaleContextHolder.getLocale());
    }

    public String text(String key, Map<String, Object> params, Locale locale) {
        String template;
        try {
            // null en arguments : le modèle revient brut, sans passer par MessageFormat.
            template = messageSource.getMessage(key, null, locale);
        } catch (NoSuchMessageException e) {
            // Ne devrait pas arriver (les codes sont vérifiés au démarrage), mais un texte
            // manquant ne doit pas provoquer une seconde erreur : on renvoie la clé.
            log.error("Texte absent pour la clé {}", key);
            return key;
        }
        if (params == null || params.isEmpty()) {
            return template;
        }
        String message = template;
        for (Map.Entry<String, Object> param : params.entrySet()) {
            message = message.replace("{" + param.getKey() + "}", format(param.getValue()));
        }
        return message;
    }

    private static String format(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal amount) {
            return AMOUNT_FORMAT.format(amount.stripTrailingZeros());
        }
        if (value instanceof Number number) {
            return AMOUNT_FORMAT.format(number);
        }
        return String.valueOf(value);
    }
}
