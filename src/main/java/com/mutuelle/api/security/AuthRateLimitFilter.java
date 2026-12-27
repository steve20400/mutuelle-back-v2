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
        // Seules les tentatives de connexion sont comptées. Le renouvellement de jeton et
        // les routes du code secret exigent déjà un jeton valide : elles ne servent pas à
        // deviner un mot de passe.
        if (!properties.enabled() || !HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return !(path.equals(Routes.AUTH + "/login-membre") || path.equals(Routes.AUTH + "/login-administration"));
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
     * Adresse d'origine. Render place un mandataire devant l'application : sans lire
     * {@code X-Forwarded-For}, toutes les demandes paraîtraient venir de la même machine et
     * la limitation bloquerait tout le monde d'un coup. On ne retient que la première
     * adresse, la seule que le mandataire ait ajoutée lui-même.
     */
    private static String clientAddress(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

}
