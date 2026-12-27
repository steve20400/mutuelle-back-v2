package com.mutuelle.api.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;

/** Clé, encodeur et décodeur des jetons JWT signés en HS256. */
@Configuration
@EnableConfigurationProperties({JwtProperties.class, PinProperties.class, CaptchaProperties.class,
        RateLimitProperties.class, PushProperties.class, MailProperties.class})
@Slf4j
public class JwtConfig {

    /** Valeur de la revendication « usage » d'un jeton d'accès. */
    public static final String ACCESS_USAGE = "access";

    /** Valeur de la revendication « usage » d'un jeton de renouvellement. */
    public static final String REFRESH_USAGE = "refresh";

    /**
     * Valeur de la revendication « usage » d'un jeton de code secret (tâche T4).
     * Il prouve qu'un code correct vient d'être saisi, et ne donne accès à rien par
     * lui-même : il voyage dans l'en-tête {@code X-Pin-Token}, jamais en Authorization.
     */
    public static final String PIN_USAGE = "pin";

    @Bean
    public SecretKey jwtKey(JwtProperties properties) {
        byte[] keyBytes;
        if (properties.secret() == null || properties.secret().isBlank()) {
            keyBytes = new byte[32];
            new SecureRandom().nextBytes(keyBytes);
            log.warn("[SECURITE] SECURITY_JWT_SECRET absent : clé aléatoire générée, "
                    + "les jetons délivrés ne survivront pas à un redémarrage.");
        } else {
            keyBytes = properties.secret().getBytes(StandardCharsets.UTF_8);
            if (keyBytes.length < 32) {
                throw new IllegalStateException("SECURITY_JWT_SECRET doit contenir au moins 32 octets (HS256).");
            }
        }
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(jwtKey));
    }

    /** Décodeur des requêtes : seuls les jetons d'accès sont acceptés, jamais ceux de renouvellement. */
    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtKey) {
        return decoder(jwtKey, ACCESS_USAGE);
    }

    /** Décodeur qui vérifie la signature, les dates et l'usage attendu du jeton. */
    public static NimbusJwtDecoder decoder(SecretKey key, String usage) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        List<OAuth2TokenValidator<Jwt>> validators = List.of(
                JwtValidators.createDefault(),
                new JwtClaimValidator<String>("usage", usage::equals));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validators));
        return decoder;
    }
}
