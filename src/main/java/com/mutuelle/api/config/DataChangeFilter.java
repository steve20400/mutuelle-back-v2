package com.mutuelle.api.config;

import com.mutuelle.api.event.DataChangeNotifier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Prévient le flux temps réel après chaque demande qui a modifié des données.
 *
 * <p>Envoi <b>approximatif</b>, tiré de la seule adresse appelée : il ne sait pas quel membre
 * est concerné, et son événement ne part donc que vers le bureau (tâche T12). Les opérations qui
 * concernent un membre précis publient le leur depuis le service, où cette information existe ;
 * ce filtre s'efface alors.</p>
 */
@Component
public class DataChangeFilter extends OncePerRequestFilter {

    @Autowired
    private DataChangeNotifier dataChangeNotifier;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith(Routes.EVENTS + "/")
                || path.startsWith(Routes.HELLO)
                || path.startsWith(Routes.SIMULATION + "/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        filterChain.doFilter(request, response);

        if (isMutation(request.getMethod())) {
            int status = response.getStatus();
            if (status >= 200 && status < 300 && !dataChangeNotifier.dejaPublie()) {
                // Rien n'est envoyé ici si le service a déjà publié un événement précis
                // (tâche T12) : sans ce garde-fou, chaque opération en enverrait deux, un
                // précis et un approximatif. Et le jour où une route de plus publie le sien,
                // ce filtre s'efface tout seul — il n'y a aucune liste à tenir à jour.
                String path = request.getRequestURI();
                dataChangeNotifier.notifyChanges(
                        dataChangeNotifier.resolveScopes(path), path);
            }
        }
    }

    private boolean isMutation(String method) {
        return "POST".equals(method)
                || "PUT".equals(method)
                || "PATCH".equals(method)
                || "DELETE".equals(method);
    }
}
