package com.mutuelle.api.security;

import com.mutuelle.api.config.JwtConfig;
import com.mutuelle.api.config.PinProperties;
import com.mutuelle.api.config.Routes;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.SecurityErrorWriter;
import com.mutuelle.api.service.PinService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.util.List;

/**
 * Exige le code secret avant toute opération d'argent (tâche T5).
 *
 * <p>Une session ouverte ne suffit pas : un téléphone déverrouillé et posé sur une table
 * permettrait d'envoyer une demande de retrait. Ces routes réclament donc, en plus du
 * jeton de connexion, la preuve qu'un code secret vient d'être saisi — le jeton court
 * délivré par {@code /api/auth/pin/verify} (tâche T4), envoyé dans l'en-tête
 * {@code X-Pin-Token}.</p>
 *
 * <p>Le jeton est lié au compte : son sujet doit être celui du jeton de connexion. Sans
 * cette vérification, la preuve obtenue sur un compte servirait sur un autre.</p>
 *
 * <p><b>La preuve n'est exigée que des comptes qui ont réellement choisi un code.</b> On ne
 * peut pas réclamer un code à quelqu'un qui n'en a pas : le refuser reviendrait à lui
 * interdire toute opération. La protection s'allume donc compte par compte, à mesure que
 * les membres choisissent leur code, ce qui permet de l'activer sans attendre que tout le
 * monde l'ait fait. Un compte sans code reste à l'abri par son mot de passe et son jeton,
 * comme avant ; c'est à l'application de pousser à en choisir un.</p>
 */
@Component
public class PinStepUpFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(PinStepUpFilter.class);

    /** En-tête qui porte la preuve de saisie du code. */
    public static final String PIN_TOKEN_HEADER = "X-Pin-Token";

    /**
     * Les routes qui font bouger de l'argent, demandes des membres et validations du
     * bureau. Toutes en POST. Les lectures ne sont pas concernées : masquer un solde est
     * l'affaire de l'application, pas du serveur.
     */
    private static final List<String> MONEY_ROUTES = List.of(
            // Demandes d'un membre
            Routes.PAYMENTS + "/inscription",
            Routes.PAYMENTS + "/solidarite",
            Routes.PAYMENTS + "/epargne",
            Routes.API + "/sorties/demande-pret",
            Routes.API + "/sorties/demande-retrait",
            Routes.API + "/sorties/demande-aide",
            Routes.REPAYMENTS,
            // Validations et refus du bureau
            Routes.PAYMENTS + "/{id}/accepter",
            Routes.PAYMENTS + "/{id}/refuser",
            Routes.API + "/sorties/{id}/accepter-sg",
            Routes.API + "/sorties/{id}/refuser-sg",
            Routes.API + "/sorties/{id}/accepter-tr",
            Routes.API + "/sorties/{id}/refuser-tr",
            Routes.REPAYMENTS + "/{id}/valider",
            Routes.REPAYMENTS + "/{id}/refuser");

    private final List<PathPattern> moneyPatterns;
    private final PinProperties properties;
    private final NimbusJwtDecoder pinDecoder;
    private final SecurityErrorWriter errorWriter;
    private final PinService pinService;

    public PinStepUpFilter(PinProperties properties, SecretKey jwtKey, SecurityErrorWriter errorWriter,
                           PinService pinService) {
        PathPatternParser parser = new PathPatternParser();
        this.moneyPatterns = MONEY_ROUTES.stream().map(parser::parse).toList();
        this.properties = properties;
        // Même clé que les autres jetons, mais seul l'usage « pin » est accepté : un jeton
        // d'accès ne peut pas servir de preuve de code, et réciproquement.
        this.pinDecoder = JwtConfig.decoder(jwtKey, JwtConfig.PIN_USAGE);
        this.errorWriter = errorWriter;
        this.pinService = pinService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.required() || !HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }
        return !isMoneyRoute(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            // Pas encore authentifié : la chaîne de sécurité répondra elle-même 401.
            chain.doFilter(request, response);
            return;
        }

        if (!pinService.hasPin()) {
            // Aucun code choisi sur ce compte : il n'y a rien à prouver. Exiger une preuve
            // ici reviendrait à interdire toute opération à ce membre.
            chain.doFilter(request, response);
            return;
        }

        String token = request.getHeader(PIN_TOKEN_HEADER);
        if (token == null || token.isBlank()) {
            refuse(request, response, "aucune preuve de code secret");
            return;
        }

        Jwt pinToken;
        try {
            pinToken = pinDecoder.decode(token);
        } catch (JwtException e) {
            refuse(request, response, "preuve de code secret invalide ou expirée");
            return;
        }

        if (!authentication.getName().equals(pinToken.getSubject())) {
            // La preuve appartient à un autre compte : elle ne vaut rien ici.
            refuse(request, response, "preuve de code secret d'un autre compte");
            return;
        }

        chain.doFilter(request, response);
    }

    private void refuse(HttpServletRequest request, HttpServletResponse response, String raison)
            throws IOException {
        log.debug("[CODE SECRET] {} refusée sur {} : {}", request.getMethod(), request.getRequestURI(), raison);
        errorWriter.write(request, response, ErrorCode.PIN_REQUIRED);
    }

    private boolean isMoneyRoute(HttpServletRequest request) {
        PathContainer path = PathContainer.parsePath(request.getRequestURI());
        return moneyPatterns.stream().anyMatch(pattern -> pattern.matches(path));
    }
}
