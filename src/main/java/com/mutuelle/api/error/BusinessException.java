package com.mutuelle.api.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Règle métier non respectée (tâche T0).
 *
 * <p>Elle ne porte pas un texte, mais un {@link ErrorCode} et les valeurs qui permettent
 * de l'expliquer : {@code new BusinessException(ErrorCode.AMOUNT_TOO_HIGH, "max", 500000)}.
 * {@code GlobalExceptionHandler} la transforme en réponse {@code ProblemDetail}, dans
 * laquelle le client lit le code pour choisir son propre texte, et les paramètres pour le
 * compléter.</p>
 *
 * <p>Depuis la tâche T1, le texte français n'est plus composé ici : il vient du fichier
 * {@code i18n/messages.properties} par {@link Messages}, qui est un composant Spring.
 * Une exception peut être levée n'importe où, y compris là où rien n'est injecté : elle
 * reste donc volontairement muette. {@link #getMessage()} ne sert qu'aux journaux du
 * serveur et n'est jamais montré à un utilisateur.</p>
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode code;
    private final transient Map<String, Object> params;

    public BusinessException(ErrorCode code) {
        this(code, Map.of());
    }

    public BusinessException(ErrorCode code, Map<String, Object> params) {
        super(describe(code, params), null, false, false);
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

    /** Pour les journaux du serveur : le code et ses valeurs, pas une phrase. */
    private static String describe(ErrorCode code, Map<String, Object> params) {
        return params.isEmpty() ? code.name() : code.name() + " " + params;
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
