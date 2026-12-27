package com.mutuelle.api.security;

import com.mutuelle.api.config.RateLimitProperties;
import com.mutuelle.api.config.Routes;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.SecurityErrorWriter;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limite le nombre de tentatives de connexion (tâche T7).
 *
 * <p>Le contrôle anti-robot protège l'écran de connexion, mais un script n'a pas besoin de
 * l'écran : il appelle {@code /api/auth/login-membre} directement. C'est le serveur qui doit
 * donc compter. Au plus <b>cinq tentatives par minute et par adresse d'origine</b> par défaut,
 * réglable ; au-delà, la demande est refusée avec le délai d'attente.</p>
 *
 * <p><b>Pourquoi pas aussi un compteur par identifiant</b>, comme la fiche le proposait :
 * l'identifiant voyage dans le corps JSON de la demande, qu'un filtre ne peut pas lire sans
 * consommer le flux et empêcher le contrôleur de le relire. Le contourner demanderait de
 * mettre le corps en cache sur la route la plus critique de l'application. Surtout, ce
 * compteur ferait double emploi avec le verrouillage du compte
 * ({@code LoginAttemptService}), qui couvre exactement le même cas — un script acharné sur
 * un seul compte depuis plusieurs adresses — et le couvre mieux : cinq échecs ferment le
 * compte un quart d'heure, et cela est écrit en base plutôt que gardé en mémoire.</p>
 *
 * <p>Les compteurs vivent en mémoire. Un seul serveur tourne, et un redémarrage les remet à
 * zéro — ce qui est acceptable : le verrouillage du compte ({@code LoginAttemptService}),
 * lui, est écrit en base et survit.</p>
 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);

    /**
     * Nombre de compteurs gardés en mémoire. Au-delà, les plus anciens sont oubliés : sans
     * cette borne, un script changeant d'identifiant à chaque essai ferait enfler la
     * mémoire jusqu'à faire tomber le serveur — la limitation deviendrait l'attaque.
     */
    private static final int MAX_TRACKED = 10_000;

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final SecurityErrorWriter errorWriter;
    private final RateLimitProperties properties;

    public AuthRateLimitFilter(SecurityErrorWriter errorWriter, RateLimitProperties properties) {
        this.errorWriter = errorWriter;
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Les routes comptées sont celles qu'on peut essayer sans être connecté : les deux
        // connexions, et les deux étapes du mot de passe oublié (tâche T10). Le renouvellement
        // de jeton et les routes du code secret exigent déjà un jeton valide : elles ne servent
        // pas à deviner un mot de passe.
        //
        // Pourquoi le mot de passe oublié : « forgot » envoie un courriel à chaque appel, et
        // « reset » essaie un code. Les protections par compte existent — trois demandes par
        // heure, cinq essais par code — mais elles ne voient qu'un compte à la fois ; seule la
        // limitation par adresse arrête un script qui balaie des centaines d'adresses.
        if (!properties.enabled() || !HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return !(path.equals(Routes.AUTH + "/login-membre") || path.equals(Routes.AUTH + "/login-administration")
                || path.equals(Routes.AUTH + "/password/forgot") || path.equals(Routes.AUTH + "/password/reset"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long wait = waitFor(clientAddress(request));
        if (wait > 0) {
            log.warn("[CONNEXION] Trop de tentatives depuis {} : {} s d'attente", clientAddress(request), wait);
            response.setHeader("Retry-After", String.valueOf(wait));
            errorWriter.write(request, response, ErrorCode.TOO_MANY_ATTEMPTS, Map.of("seconds", wait));
            return;
        }
        chain.doFilter(request, response);
    }

    /** Consomme une tentative pour cette adresse ; renvoie les secondes à attendre, ou 0. */
    private long waitFor(String address) {
        if (buckets.size() > MAX_TRACKED) {
            buckets.clear();
            log.info("[CONNEXION] Compteurs de tentatives remis a zero ({} suivis)", MAX_TRACKED);
        }
        Bucket bucket = buckets.computeIfAbsent(address, ignored -> Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(properties.maxAttempts())
                        .refillGreedy(properties.maxAttempts(), properties.window())
                        .build())
                .build());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return 0;
        }
        return Math.max(1, Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds());
    }

    /**
     * Adresse d'origine de la demande.
     *
     * <p>C'est Spring qui la résout, grâce à {@code server.forward-headers-strategy=framework} :
     * son filtre lit les en-têtes {@code X-Forwarded-*} posés par le mandataire de l'hébergeur
     * et renseigne l'adresse d'origine. On ne l'interprète donc plus ici.</p>
     *
     * <p>Une première version analysait l'en-tête à la main. Elle ne fonctionnait pas en
     * production : chaque demande tombait dans un compteur différent, et la limitation ne
     * s'est jamais déclenchée, alors qu'elle se déclenchait en vérification automatique, où
     * il n'y a pas de mandataire. Mieux vaut un mécanisme éprouvé qu'une lecture d'en-tête
     * écrite à la main, dont on découvre qu'elle était fausse une fois en ligne.</p>
     *
     * <p>Cela suppose que le mandataire de l'hébergeur écrase l'en-tête reçu du client, ce
     * qui est l'usage d'une plateforme de ce genre. S'il se contentait de l'allonger, un
     * client pourrait annoncer une fausse adresse et obtenir un compteur neuf ; le
     * verrouillage du compte, lui, resterait efficace, puisqu'il compte par compte et en
     * base. Pour en avoir le cœur net, les journaux de l'hébergeur montrent l'en-tête reçu.</p>
     */
    private static String clientAddress(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

}
