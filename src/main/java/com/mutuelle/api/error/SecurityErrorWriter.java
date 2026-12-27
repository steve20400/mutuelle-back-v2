package com.mutuelle.api.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Écrit les refus de la chaîne de sécurité dans la même forme que les autres erreurs
 * (tâche T0).
 *
 * <p>Un jeton absent ou invalide est rejeté par un filtre, avant d'atteindre le moindre
 * contrôleur : {@code GlobalExceptionHandler} ne le voit jamais. Sans cette classe,
 * Spring Security répondrait un 401 au corps vide, et le mobile afficherait « une erreur
 * est survenue » sans savoir qu'il s'agit d'une session expirée à renouveler.</p>
 *
 * <p>Le corps est écrit à la main, sans {@code ObjectMapper} : à cet endroit de la chaîne,
 * aucun convertisseur de message n'est garanti, et Spring Boot 4 n'expose plus toujours
 * un bean {@code ObjectMapper}. Les seules valeurs variables — le texte du code, lu dans
 * {@code i18n/messages.properties}, et l'adresse appelée — passent par {@link #escape(String)}.</p>
 */
@Component
public class SecurityErrorWriter implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final Messages messages;

    public SecurityErrorWriter(Messages messages) {
        this.messages = messages;
    }

    /** Jeton absent, expiré ou falsifié. */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException exception) throws IOException {
        write(request, response, ErrorCode.UNAUTHENTICATED);
    }

    /** Jeton valide, rôle insuffisant. */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException exception) throws IOException {
        write(request, response, ErrorCode.FORBIDDEN_ROLE);
    }

    /**
     * Écrit n'importe quel refus de la chaîne dans cette forme. Public pour que les
     * filtres ajoutés plus tard — celui du code secret, par exemple — répondent comme
     * le reste plutôt que de réinventer un corps de réponse.
     */
    public void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code)
            throws IOException {
        write(request, response, code, Map.of());
    }

    /** Même chose, avec les valeurs qui complètent le message et partent dans « params ». */
    public void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code,
                      Map<String, Object> params) throws IOException {
        String message = escape(messages.error(code, params));
        String body = "{\"type\":\"about:blank\""
                + ",\"status\":" + code.status().value()
                + ",\"detail\":\"" + message + "\""
                + ",\"code\":\"" + code.name() + "\""
                + ",\"params\":" + json(params)
                + ",\"message\":\"" + message + "\""
                + ",\"path\":\"" + escape(request.getRequestURI()) + "\"}";

        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(body);
    }

    /**
     * Écrit les paramètres en JSON. Seules des valeurs simples y figurent — un nombre de
     * secondes, de minutes — donc pas besoin d'une bibliothèque : un nombre s'écrit tel
     * quel, tout le reste entre guillemets et échappé.
     */
    private static String json(Map<String, Object> params) {
        if (params == null || params.isEmpty()) {
            return "{}";
        }
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> param : params.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            out.append('"').append(escape(param.getKey())).append("\":");
            Object value = param.getValue();
            if (value instanceof Number) {
                out.append(value);
            } else {
                out.append('"').append(escape(String.valueOf(value))).append('"');
            }
        }
        return out.append('}').toString();
    }

    /** Échappement JSON des guillemets, barres obliques inverses et caractères de contrôle. */
    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder escaped = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (character < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) character));
                    } else {
                        escaped.append(character);
                    }
                }
            }
        }
        return escaped.toString();
    }
}
