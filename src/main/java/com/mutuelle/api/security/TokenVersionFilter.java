package com.mutuelle.api.security;

import com.mutuelle.api.config.JwtConfig;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.SecurityErrorWriter;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PosteRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Refuse les jetons délivrés avant le dernier changement de mot de passe (tâche T10).
 *
 * <p>C'est ce filtre qui donne un sens au changement de mot de passe. Sans lui, changer son
 * mot de passe ne fermait aucune session : les jetons déjà délivrés restaient valables jusqu'à
 * leur échéance, et le jeton de renouvellement permettait d'en obtenir de neufs pendant des
 * mois. Quelqu'un qui avait vu le mot de passe par-dessus l'épaule, ou qui gardait un
 * téléphone déjà connecté, le restait quoi qu'on fasse.</p>
 *
 * <p>Le mécanisme tient en un numéro. Chaque compte porte en base sa <i>génération</i>, recopiée
 * dans chaque jeton délivré. Changer le mot de passe l'incrémente ; les jetons en circulation
 * gardent l'ancien numéro et sont refusés à la demande suivante, sur tous les téléphones à la
 * fois. Reconnecté, le téléphone reçoit un jeton portant le nouveau numéro.</p>
 *
 * <p><b>Le prix</b> : une lecture par demande authentifiée, d'une seule colonne sur la clé
 * primaire. Garder la liste en mémoire éviterait cette lecture, mais au prix d'un cache à
 * invalider — c'est-à-dire d'une fenêtre pendant laquelle un jeton révoqué passerait encore.
 * Pour une mutuelle d'une soixantaine de membres, la lecture est le bon marché.</p>
 *
 * <p>Comme {@code PinStepUpFilter}, ce filtre n'est installé que lorsque le jeton est exigé :
 * {@code SecurityConfig} s'arrête avant de l'ajouter quand {@code SECURITY_JWT_REQUIRED=false}.
 * Il n'y a alors aucune demande authentifiée, donc rien à contrôler.</p>
 */
@Component
public class TokenVersionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TokenVersionFilter.class);

    private final MembreRepository membres;
    private final PosteRepository postes;
    private final SecurityErrorWriter errorWriter;

    public TokenVersionFilter(MembreRepository membres, PosteRepository postes,
                              SecurityErrorWriter errorWriter) {
        this.membres = membres;
        this.postes = postes;
        this.errorWriter = errorWriter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            // Route ouverte, ou pas encore authentifiée : la chaîne de sécurité s'en charge.
            chain.doFilter(request, response);
            return;
        }

        Optional<Integer> enBase = versionEnBase(jwt, authentication);
        if (enBase.isEmpty()) {
            // Compte introuvable : le poste a été réaffecté, ou le compte supprimé. Le jeton
            // ne désigne plus personne.
            refuser(request, response, jwt, "compte introuvable");
            return;
        }
        int actuelle = enBase.get();
        if (actuelle != JwtConfig.tokenVersion(jwt)) {
            refuser(request, response, jwt, "mot de passe change depuis");
            return;
        }
        chain.doFilter(request, response);
    }

    /** La génération en vigueur pour le compte que ce jeton désigne. */
    private Optional<Integer> versionEnBase(Jwt jwt, Authentication authentication) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        boolean membre = roles != null && roles.contains("MEMBRE");
        return membre
                ? membres.versionJetonDe(authentication.getName())
                : postes.versionJetonDe(authentication.getName());
    }

    private void refuser(HttpServletRequest request, HttpServletResponse response, Jwt jwt, String raison)
            throws IOException {
        log.info("[SESSION] Jeton refuse pour {} : {}", jwt.getSubject(), raison);
        // Le contexte est vidé : la suite de la chaîne ne doit pas voir une authentification
        // que l'on vient de refuser.
        SecurityContextHolder.clearContext();
        errorWriter.write(request, response, ErrorCode.SESSION_REVOKED);
    }
}
