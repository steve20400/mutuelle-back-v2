package com.mutuelle.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import com.mutuelle.api.error.SecurityErrorWriter;
import com.mutuelle.api.security.TokenVersionFilter;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String SG = "SECRETAIRE_GENERAL";
    private static final String TR = "TRESORIER";
    private static final String PRESIDENT = "PRESIDENT";
    private static final String COMMISSAIRE = "COMMISSAIRE_AUX_COMPTES";
    private static final String[] BOARD = {SG, TR, PRESIDENT, COMMISSAIRE};

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtProperties properties,
                                                   JwtDecoder jwtDecoder,
                                                   SecurityErrorWriter errorWriter,
                                                   TokenVersionFilter tokenVersionFilter) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable());

        if (!properties.required()) {
            // Comportement livré, conservé tant que les clients n'envoient pas le jeton.
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        http
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.POST,
                        Routes.AUTH + "/login-membre", Routes.AUTH + "/login-administration", Routes.AUTH + "/refresh").permitAll()
                // Mot de passe oublié (tâche T10) : qui a oublié son mot de passe ne peut pas
                // se connecter pour le dire. Ces deux routes sont limitées par adresse
                // (AuthRateLimitFilter), par compte (trois demandes par heure) et par code
                // (cinq essais), et ne révèlent jamais si un compte existe.
                .requestMatchers(HttpMethod.POST,
                        Routes.AUTH + "/password/forgot", Routes.AUTH + "/password/reset").permitAll()
                .requestMatchers(Routes.HELLO, "/error", Routes.SWAGGER_UI, Routes.SWAGGER_PAGE, Routes.OPENAPI).permitAll()
                // Page du contrôle anti-robot : elle s'affiche avant toute connexion (T7).
                .requestMatchers(HttpMethod.GET, Routes.CAPTCHA).permitAll()
                // Page « Ce n'est pas moi » (T11) : ouverte depuis un courriel, dans un
                // navigateur où le titulaire n'est pas connecté. C'est le jeton du lien qui
                // autorise — 256 bits tirés au sort, valable 24 heures, à usage unique. Les
                // deux méthodes sont ouvertes : l'affichage ne change rien, seule la
                // confirmation agit.
                .requestMatchers(Routes.NOT_ME + "/**").permitAll()
                // Formulaire d'inscription (T18) : la personne invitee n'a pas encore de compte,
                // c'est precisement ce qu'on lui propose. Le jeton du lien autorise, et le
                // secretaire general valide ensuite — un lien transfere ne suffit donc pas a
                // entrer dans la mutuelle.
                .requestMatchers(Routes.INSCRIPTION + "/**").permitAll()
                // Rappels des operateurs de telephonie (T16) : c'est l'operateur qui appelle,
                // pas le membre, donc aucun jeton de connexion. Le jeton de l'adresse montre que
                // l'appel vient de lui — et rien de plus : on reinterroge l'operateur avant de
                // conclure quoi que ce soit. L'adresse etant publique, un appel sans jeton
                // valable est simplement ignore.
                .requestMatchers(Routes.OPERATOR_CALLBACKS).permitAll()

                // Membres : création par le secrétaire général, liste pour le bureau,
                // fiche et données personnelles pour le membre lui-même ou le bureau.
                // Inviter a s'inscrire et se prononcer sur les fiches : secretaire general (T18).
                // Declare AVANT la regle de « /{membreId}/** », qui laisserait passer tout le bureau.
                .requestMatchers(Routes.MEMBERS + "/invitations", Routes.MEMBERS + "/invitations/**").hasRole(SG)
                .requestMatchers(HttpMethod.POST, Routes.MEMBERS).hasRole(SG)
                .requestMatchers(HttpMethod.GET, Routes.MEMBERS).hasAnyRole(BOARD)
                .requestMatchers(HttpMethod.POST, Routes.MEMBERS + "/{membreId}/modifier-mot-de-passe").access(ownerOr())
                // Mot de passe provisoire : le secrétaire général seul (tâche T10). La règle est
                // posée avant celle de « /{membreId}/** », qui laisserait passer tout le bureau
                // et le membre lui-même.
                .requestMatchers(HttpMethod.POST, Routes.MEMBERS + "/{membreId}/reinitialiser-mot-de-passe").hasRole(SG)
                // Rouvrir un compte bloqué après une opération contestée (T11) : le trésorier
                // et le président, qui sont ceux que la contestation prévient.
                .requestMatchers(HttpMethod.POST, Routes.MEMBERS + "/{membreId}/debloquer").hasAnyRole(TR, PRESIDENT)
                .requestMatchers(HttpMethod.PUT, Routes.MEMBERS + "/{membreId}").access(ownerOr(SG))
                .requestMatchers(Routes.MEMBERS + "/{membreId}", Routes.MEMBERS + "/{membreId}/**").access(ownerOr(BOARD))
                .requestMatchers(HttpMethod.GET, Routes.PAYMENTS + "/membre/{membreId}").access(ownerOr(BOARD))

                // Exercices, paramètres, types d'aides, postes, horloge : écriture par le secrétaire général.
                .requestMatchers(HttpMethod.POST, Routes.FISCAL_YEARS + "/**", Routes.AID_SETTINGS, Routes.SIMULATION + "/horloge").hasRole(SG)
                .requestMatchers(HttpMethod.PUT, Routes.SETTINGS, Routes.AID_SETTINGS + "/**", Routes.POSITIONS + "/**").hasRole(SG)
                .requestMatchers(HttpMethod.DELETE, Routes.AID_SETTINGS + "/**", Routes.SIMULATION + "/horloge").hasRole(SG)

                // Circuit des sorties : premier niveau secrétaire général, second niveau trésorier.
                .requestMatchers(Routes.DISBURSEMENTS + "/en-attente-sg", Routes.DISBURSEMENTS + "/*/accepter-sg", Routes.DISBURSEMENTS + "/*/refuser-sg").hasRole(SG)
                .requestMatchers(Routes.DISBURSEMENTS + "/en-attente-tr", Routes.DISBURSEMENTS + "/*/accepter-tr", Routes.DISBURSEMENTS + "/*/refuser-tr").hasRole(TR)

                // Validation des versements et des remboursements par le trésorier.
                .requestMatchers(Routes.PAYMENTS + "/*/accepter", Routes.PAYMENTS + "/*/refuser").hasRole(TR)
                .requestMatchers(HttpMethod.GET, Routes.PAYMENTS + "/en-attente").hasAnyRole(TR, SG)
                .requestMatchers(Routes.REPAYMENTS + "/en-attente", Routes.REPAYMENTS + "/*/valider", Routes.REPAYMENTS + "/*/refuser").hasRole(TR)

                // Prêts : pénalités par le secrétaire général, échéances par le secrétaire général ou le président.
                .requestMatchers(Routes.LOANS + "/*/appliquer-penalite").hasRole(SG)
                .requestMatchers(Routes.LOANS + "/verifier-echeances").hasAnyRole(SG, PRESIDENT)

                // Journal des opérations (tâche T13) : président et commissaire aux comptes, et
                // eux seuls. Le secrétaire général en est écarté volontairement — le journal
                // existe pour contrôler les actes du bureau, et celui qui en fait le plus ne
                // décide pas de ce qui s'y lit. En lecture seule : aucune autre méthode n'est
                // ouverte, et la base refuse de toute façon toute modification de ces lignes.
                .requestMatchers(HttpMethod.GET, Routes.JOURNAL, Routes.JOURNAL + "/**")
                        .hasAnyRole(PRESIDENT, COMMISSAIRE)

                // Listes globales : bureau uniquement.
                .requestMatchers(HttpMethod.GET, Routes.PAYMENTS, Routes.DISBURSEMENTS, Routes.LOANS).hasAnyRole(BOARD)

                // Le reste (demandes du membre, paramètres en lecture, flux temps réel…) : utilisateur connecté.
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth2 -> oauth2
                .bearerTokenResolver(tokenResolver())
                .authenticationEntryPoint(errorWriter)
                .accessDeniedHandler(errorWriter)
                .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(rolesConverter())))
            // Les refus émis hors du serveur de ressources (route protégée sans aucun jeton)
            // passent par les mêmes écrivains : une seule forme d'erreur pour le client.
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(errorWriter)
                .accessDeniedHandler(errorWriter))
            // Après l'authentification, et seulement si le jeton est exigé : le code secret
            // avant une opération d'argent (tâche T5). Le filtre a besoin de savoir qui est
            // connecté, il vient donc après la lecture du jeton.
            // Après la lecture du jeton : refuser ceux délivrés avant le dernier changement de
            // mot de passe (tâche T10). Une session fermée doit l'être avant tout le reste.
            //
            // Le code secret exigé avant une opération d'argent (tâche T5) n'est plus ici : il
            // dépend du niveau déclaré sur la méthode du contrôleur (tâche T11), qu'un filtre ne
            // peut pas lire puisqu'il s'exécute avant que Spring ait choisi la méthode. C'est
            // SecurityLevelInterceptor qui s'en charge, après le contrôle des rôles et avant la
            // lecture du corps de la demande.
            .addFilterAfter(tokenVersionFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /**
     * Le membre lui-même (jeton de membre dont le sujet est l'identifiant présent dans
     * l'adresse) ou l'un des rôles donnés.
     */
    private static AuthorizationManager<RequestAuthorizationContext> ownerOr(String... roles) {
        Set<String> authorities = Arrays.stream(roles).map(role -> "ROLE_" + role).collect(Collectors.toSet());
        return (authentication, context) -> {
            Authentication a = authentication.get();
            if (a == null || !a.isAuthenticated()) {
                return new AuthorizationDecision(false);
            }
            boolean roleGranted = a.getAuthorities().stream()
                    .anyMatch(authority -> authorities.contains(authority.getAuthority()));
            boolean isOwner = a.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_MEMBRE".equals(authority.getAuthority()))
                    && a.getName().equals(context.getVariables().get("membreId"));
            return new AuthorizationDecision(roleGranted || isOwner);
        };
    }

    /** La revendication « roles » du jeton devient les rôles Spring (MEMBRE devient ROLE_MEMBRE). */
    private static JwtAuthenticationConverter rolesConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    /**
     * Jeton lu dans l'en-tête Authorization, ou en paramètre d'adresse pour le seul flux SSE :
     * l'API EventSource des navigateurs ne sait pas envoyer d'en-tête.
     */
    private static BearerTokenResolver tokenResolver() {
        DefaultBearerTokenResolver headerResolver = new DefaultBearerTokenResolver();
        DefaultBearerTokenResolver queryResolver = new DefaultBearerTokenResolver();
        queryResolver.setAllowUriQueryParameter(true);
        return request -> (Routes.EVENTS + "/stream").equals(request.getRequestURI())
                ? queryResolver.resolve(request)
                : headerResolver.resolve(request);
    }
}
