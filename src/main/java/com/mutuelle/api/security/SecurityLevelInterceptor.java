package com.mutuelle.api.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Lit {@link RequiresSecurityLevel} sur la méthode appelée et tient son exigence (tâche T11).
 *
 * <p><b>Pourquoi un intercepteur et non un filtre.</b> Le document des tâches parlait d'une
 * annotation « lue par le filtre de la tâche T5 ». Un filtre s'exécute avant que Spring ait
 * déterminé quelle méthode répondra : il ne peut donc pas lire une annotation posée sur elle,
 * et devait se rabattre sur une liste d'adresses tenue à la main — c'est précisément ce que
 * cette tâche remplace. L'intercepteur, lui, reçoit la méthode. Il s'exécute après
 * l'authentification et le contrôle des rôles, et <b>avant la lecture du corps de la
 * demande</b> : l'exigence est donc tenue avant même que les données n'existent côté serveur,
 * et bien avant tout enregistrement.</p>
 *
 * <p>Conséquence voulue du nouvel ordre : un membre qui appelle une route réservée au bureau
 * reçoit maintenant « rôle insuffisant » plutôt que « code secret exigé ». C'est la bonne
 * réponse — on ne réclame pas un code pour une opération qu'il n'a de toute façon pas le droit
 * de faire.</p>
 *
 * <p>Le code de confirmation n'est consommé qu'au retour, et seulement si l'opération a
 * réellement abouti : {@link #postHandle} n'est pas appelé quand la méthode lève une
 * exception, et le statut de la réponse est déjà connu à ce moment.</p>
 */
@Component
public class SecurityLevelInterceptor implements HandlerInterceptor {

    private final TransactionSecurity transactionSecurity;

    public SecurityLevelInterceptor(TransactionSecurity transactionSecurity) {
        this.transactionSecurity = transactionSecurity;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        transactionSecurity.require(niveauDe(handler));
        return true;
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler,
                           org.springframework.web.servlet.ModelAndView modelAndView) {
        if (response.getStatus() < 400) {
            transactionSecurity.operationReussie();
        }
    }

    /**
     * Niveau déclaré sur la méthode, à défaut sur le contrôleur, à défaut
     * {@link SecurityLevel#CONSULTATION} — l'absence d'annotation n'ouvre rien que la session
     * n'ouvrait déjà, et le contrôle par rôle s'applique de toute façon.
     */
    private static SecurityLevel niveauDe(Object handler) {
        if (!(handler instanceof HandlerMethod methode)) {
            // Ressource statique, page d'erreur, requête préalable CORS : rien à exiger.
            return SecurityLevel.CONSULTATION;
        }
        RequiresSecurityLevel surLaMethode = AnnotatedElementUtils
                .findMergedAnnotation(methode.getMethod(), RequiresSecurityLevel.class);
        if (surLaMethode != null) {
            return surLaMethode.value();
        }
        RequiresSecurityLevel surLaClasse = AnnotatedElementUtils
                .findMergedAnnotation(methode.getBeanType(), RequiresSecurityLevel.class);
        return surLaClasse != null ? surLaClasse.value() : SecurityLevel.CONSULTATION;
    }
}
