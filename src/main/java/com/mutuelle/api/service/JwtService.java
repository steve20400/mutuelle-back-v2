package com.mutuelle.api.service;

import com.mutuelle.api.config.JwtConfig;
import com.mutuelle.api.config.JwtProperties;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PosteRepository;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Délivre les jetons à la connexion et les renouvelle.
 *
 * <p>Revendications : {@code sub} est l'identifiant du membre (connexion membre) ou du poste
 * (connexion bureau), {@code roles} contient MEMBRE ou l'intitulé du poste, {@code membreId}
 * l'identifiant du membre concerné, {@code usage} distingue accès et renouvellement, et
 * {@code versionJeton} porte la génération du mot de passe (tâche T10).
 */
@Service
public class JwtService {

    public static final String MEMBER_ROLE = "MEMBRE";

    /** Durée de validité du jeton délivré après la saisie du code secret (tâche T4). */
    public static final Duration PIN_TOKEN_TTL = Duration.ofMinutes(5);

    private static final String ISSUER = "mutuelle-enspy";

    /** Paire de jetons renvoyée au client. */
    public record TokenPair(String accessToken, String refreshToken) {
    }

    private final JwtEncoder encoder;
    private final NimbusJwtDecoder refreshDecoder;
    private final JwtProperties properties;
    private final MembreRepository membreRepository;
    private final PosteRepository posteRepository;

    public JwtService(JwtEncoder encoder, SecretKey jwtKey, JwtProperties properties,
                      MembreRepository membreRepository, PosteRepository posteRepository) {
        this.encoder = encoder;
        this.refreshDecoder = JwtConfig.decoder(jwtKey, JwtConfig.REFRESH_USAGE);
        this.properties = properties;
        this.membreRepository = membreRepository;
        this.posteRepository = posteRepository;
    }

    public TokenPair forMember(Membre membre) {
        return issue(membre.getId(), MEMBER_ROLE, membre.getId(), version(membre.getVersionJeton()));
    }

    public TokenPair forPosition(Poste poste) {
        String memberId = poste.getMembre() != null ? poste.getMembre().getId() : null;
        return issue(poste.getId(), poste.getIntitule().name(), memberId, version(poste.getVersionJeton()));
    }

    /**
     * Nouvelle paire de jetons à partir d'un jeton de renouvellement valide. Le titulaire est
     * relu en base : un poste réaffecté ou un compte supprimé ne peut plus être renouvelé.
     *
     * <p>La génération du jeton est comparée à celle de la base (tâche T10) : un mot de passe
     * changé depuis ferme la session, et le renouvellement est refusé. Sans ce contrôle, un
     * jeton de renouvellement volé rendrait le changement de mot de passe inutile — il suffirait
     * d'en demander un neuf pour rester connecté des mois.</p>
     */
    public Optional<TokenPair> refresh(String refreshTokenValue) {
        Jwt jwt;
        try {
            jwt = refreshDecoder.decode(refreshTokenValue);
        } catch (JwtException e) {
            return Optional.empty();
        }
        int porte = JwtConfig.tokenVersion(jwt);
        List<String> roles = jwt.getClaimAsStringList("roles");
        if (roles != null && roles.contains(MEMBER_ROLE)) {
            return membreRepository.findById(jwt.getSubject())
                    .filter(membre -> version(membre.getVersionJeton()) == porte)
                    .map(this::forMember);
        }
        return posteRepository.findById(jwt.getSubject())
                .filter(poste -> version(poste.getVersionJeton()) == porte)
                .map(this::forPosition);
    }

    /**
     * Jeton court délivré quand le code secret vient d'être vérifié (tâche T4). Il ne
     * remplace pas le jeton d'accès : il l'accompagne, le temps d'une opération sensible.
     * Son usage distinct l'empêche d'être accepté comme jeton d'accès.
     */
    public String issuePinToken(String subject, String memberId) {
        Instant now = Instant.now();
        // Pas de génération ici : ce jeton vit cinq minutes et n'ouvre rien par lui-même ;
        // c'est le jeton d'accès qui l'accompagne qui est contrôlé.
        return encodeToken(subject, null, memberId, null, JwtConfig.PIN_USAGE, now, PIN_TOKEN_TTL);
    }

    private TokenPair issue(String subject, String role, String memberId, Integer tokenVersion) {
        Instant now = Instant.now();
        return new TokenPair(
                encodeToken(subject, role, memberId, tokenVersion, JwtConfig.ACCESS_USAGE, now, properties.accessTokenTtl()),
                encodeToken(subject, role, memberId, tokenVersion, JwtConfig.REFRESH_USAGE, now, properties.refreshTokenTtl()));
    }

    /** Zéro quand la colonne est encore vide : c'est la valeur par défaut en base. */
    private static int version(Integer versionJeton) {
        return versionJeton == null ? 0 : versionJeton;
    }

    private String encodeToken(String subject, String role, String memberId, Integer tokenVersion,
                               String usage, Instant now, Duration ttl) {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(subject)
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .claim("usage", usage);
        if (role != null) {
            claims.claim("roles", List.of(role));
        }
        if (JwtConfig.PIN_USAGE.equals(usage)) {
            claims.claim("pin_verified", true);
        }
        if (memberId != null) {
            claims.claim("membreId", memberId);
        }
        if (tokenVersion != null) {
            claims.claim(JwtConfig.TOKEN_VERSION_CLAIM, tokenVersion);
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }
}
