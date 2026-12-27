package com.mutuelle.api.security;

import com.mutuelle.api.config.JwtConfig;
import com.mutuelle.api.config.PinProperties;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.service.PinService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;

/**
 * Vérifie la preuve de saisie du code secret (tâches T4 et T5).
 *
 * <p>Une session ouverte ne suffit pas pour faire bouger de l'argent : un téléphone
 * déverrouillé et posé sur une table permettrait d'envoyer une demande de retrait. Les
 * opérations réclament donc, en plus du jeton de connexion, le jeton court délivré par
 * {@code /api/auth/pin/verify} quand un code correct vient d'être saisi, envoyé dans
 * l'en-tête {@code X-Pin-Token}.</p>
 *
 * <p>La preuve est liée au compte : son sujet doit être celui du jeton de connexion, sans
 * quoi une preuve obtenue sur un compte servirait sur un autre.</p>
 *
 * <p><b>La preuve n'est exigée que des comptes qui ont réellement choisi un code.</b> On ne
 * peut pas réclamer un code à quelqu'un qui n'en a pas : le refuser reviendrait à lui
 * interdire toute opération. La protection s'allume donc compte par compte, à mesure que les
 * membres choisissent leur code, ce qui permet de l'activer sans attendre que tout le monde
 * l'ait fait.</p>
 *
 * <p>Le code vivait auparavant dans un filtre doublé d'une liste d'adresses. Il est ici pour
 * que le niveau exigé soit déclaré <i>sur l'opération</i> (tâche T11) : une liste tenue à part
 * s'écarte du code à la première route ajoutée, et la protection disparaît sans bruit.</p>
 */
@Component
public class PinProof {

    private static final Logger log = LoggerFactory.getLogger(PinProof.class);

    /** En-tête qui porte la preuve de saisie du code. */
    public static final String PIN_TOKEN_HEADER = "X-Pin-Token";

    private final NimbusJwtDecoder pinDecoder;
    private final PinService pinService;
    private final PinProperties properties;

    public PinProof(SecretKey jwtKey, PinService pinService, PinProperties properties) {
        // Même clé que les autres jetons, mais seul l'usage « pin » est accepté : un jeton
        // d'accès ne peut pas servir de preuve de code, et réciproquement.
        this.pinDecoder = JwtConfig.decoder(jwtKey, JwtConfig.PIN_USAGE);
        this.pinService = pinService;
        this.properties = properties;
    }

    /**
     * Refuse la demande si la preuve du code secret manque, est invalide, ou appartient à un
     * autre compte. Ne fait rien pour un compte qui n'a pas choisi de code.
     *
     * @throws BusinessException {@link ErrorCode#PIN_REQUIRED} (401)
     */
    public void require(HttpServletRequest request) {
        if (!properties.required()) {
            // Comportement conservé tant que l'application n'envoie pas l'en-tête : sans cela,
            // plus aucune demande d'argent ne passerait (tâche T5).
            return;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            // Pas authentifié : la chaîne de sécurité répond elle-même 401, et une demande de
            // code secret par-dessus n'apporterait rien.
            return;
        }
        if (!pinService.hasPin()) {
            return;
        }

        String token = request.getHeader(PIN_TOKEN_HEADER);
        if (token == null || token.isBlank()) {
            throw refuse(request, "aucune preuve de code secret");
        }

        Jwt pinToken;
        try {
            pinToken = pinDecoder.decode(token);
        } catch (JwtException e) {
            throw refuse(request, "preuve de code secret invalide ou expiree");
        }
        if (!authentication.getName().equals(pinToken.getSubject())) {
            throw refuse(request, "preuve de code secret d'un autre compte");
        }
    }

    private static BusinessException refuse(HttpServletRequest request, String raison) {
        log.debug("[CODE SECRET] {} refusee sur {} : {}", request.getMethod(), request.getRequestURI(), raison);
        return new BusinessException(ErrorCode.PIN_REQUIRED);
    }
}
