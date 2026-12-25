package com.mutuelle.api.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Écrit les refus de la chaîne de sécurité dans la même forme que les autres erreurs
 * (tâche T0).
 *
 * <p>Un jeton absent ou invalide est rejeté par un filtre, avant d'atteindre le moindre
 * contrôleur : {@code GlobalExceptionHandler} ne le voit jamais. Sans cette classe,
 * Spring Security répondrait un 401 au corps vide, et le mobile afficherait « une erreur
 * est survenue » sans savoir qu'il s'agit d'une session expirée à renouveler.</p>
 */
@Component
public class SecurityErrorWriter implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public SecurityErrorWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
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

    private void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code)
            throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("status", code.status().value());
        body.put("detail", code.messageTemplate());
        body.put("code", code.name());
        body.put("params", Map.of());
        body.put("message", code.messageTemplate());
        body.put("path", request.getRequestURI());

        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
