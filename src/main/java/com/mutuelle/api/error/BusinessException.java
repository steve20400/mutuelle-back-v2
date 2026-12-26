package com.mutuelle.api.error;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Règle métier non respectée (tâche T0).
 *
 * <p>Elle ne porte pas un texte, mais un {@link ErrorCode} et les valeurs qui permettent
 * de l'expliquer : {@code new BusinessException(ErrorCode.AMOUNT_TOO_HIGH, "max", 500000)}.
 * {@code GlobalExceptionHandler} la transforme en réponse {@code ProblemDetail}, dans
 * laquelle le client lit le code pour choisir son propre texte, et les paramètres pour le
 * compléter. Le message français est calculé ici pour les clients qui l'affichent tel quel.</p>
 */
public class BusinessException extends RuntimeException {

    /** Les montants sont écrits à la française : 500 000, et non 500,000 ou 500000.00. */
    private static final NumberFormat AMOUNT_FORMAT = NumberFormat.getNumberInstance(Locale.FRANCE);

    private final ErrorCode code;
    private final transient Map<String, Object> params;

    public BusinessException(ErrorCode code) {
        this(code, Map.of());
    }

    public BusinessException(ErrorCode code, Map<String, Object> params) {
        super(render(code, params), null, false, false);
        this.code = code;
        // Une valeur nulle est écartée plutôt que de faire échouer la construction de
        // l'exception : une erreur mal renseignée doit rester une erreur lisible.
        Map<String, Object> kept = new LinkedHashMap<>();
        params.forEach((key, value) -> {
            if (value != null) {
                kept.put(key, value);
            }
        });
        this.params = Collections.unmodifiableMap(kept);
    }

    /** Raccourci pour un seul paramètre : {@code new BusinessException(AMOUNT_TOO_HIGH, "max", 500000)}. */
    public BusinessException(ErrorCode code, String key, Object value) {
        this(code, params(key, value));
    }

    /** Raccourci pour deux paramètres. */
    public BusinessException(ErrorCode code, String key1, Object value1, String key2, Object value2) {
        this(code, params(key1, value1, key2, value2));
    }

    public ErrorCode code() {
        return code;
    }

    public Map<String, Object> params() {
        return params;
    }

    /**
     * Remplace les repères {@code {nom}} du modèle par les paramètres. Un repère sans
     * paramètre correspondant est laissé tel quel : l'erreur reste lisible même si un
     * appel a oublié une valeur.
     */
    private static String render(ErrorCode code, Map<String, Object> params) {
        String message = code.messageTemplate();
        for (Map.Entry<String, Object> param : params.entrySet()) {
            message = message.replace("{" + param.getKey() + "}",
                    param.getValue() == null ? "" : format(param.getValue()));
        }
        return message;
    }

    private static String format(Object value) {
        if (value instanceof BigDecimal amount) {
            return AMOUNT_FORMAT.format(amount.stripTrailingZeros());
        }
        if (value instanceof Number number) {
            return AMOUNT_FORMAT.format(number);
        }
        return String.valueOf(value);
    }

    /**
     * Paramètres d'une exception, en conservant l'ordre d'écriture.
     * {@code BusinessException.params("min", 0, "max", 500000)}
     */
    public static Map<String, Object> params(Object... keysAndValues) {
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keysAndValues.length; i += 2) {
            params.put(String.valueOf(keysAndValues[i]), keysAndValues[i + 1]);
        }
        return params;
    }
}
