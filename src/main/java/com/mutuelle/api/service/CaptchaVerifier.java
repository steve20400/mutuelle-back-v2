package com.mutuelle.api.service;

import com.mutuelle.api.config.CaptchaProperties;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Pattern;

/**
 * Vérifie le jeton anti-robot auprès de Cloudflare Turnstile (tâche T7).
 *
 * <p>Le client HTTP du JDK est utilisé à dessein, plutôt qu'une bibliothèque : la réponse
 * tient en un booléen, et cela évite une dépendance de plus à auditer. Le corps est lu avec
 * une expression régulière sur {@code "success": true} pour la même raison.</p>
 *
 * <p>Un appel à Cloudflare peut être lent ou échouer. En cas d'échec de l'appel lui-même —
 * réseau coupé, Cloudflare indisponible — la connexion est <b>laissée passer</b> : refuser
 * l'accès à toute la mutuelle parce qu'un service tiers est en panne serait pire que le mal.
 * Le verrouillage du compte et la limitation de débit, eux, continuent de protéger.</p>
 */
@Service
public class CaptchaVerifier {

    private static final Logger log = LoggerFactory.getLogger(CaptchaVerifier.class);

    private static final URI SITEVERIFY =
            URI.create("https://challenges.cloudflare.com/turnstile/v0/siteverify");

    private static final Pattern SUCCESS = Pattern.compile("\"success\"\\s*:\\s*true");

    private final CaptchaProperties properties;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public CaptchaVerifier(CaptchaProperties properties) {
        this.properties = properties;
    }

    /**
     * @throws BusinessException {@link ErrorCode#CAPTCHA_REQUIRED} si le jeton manque,
     *                           {@link ErrorCode#CAPTCHA_INVALID} si Cloudflare le refuse.
     */
    public void verify(String token, String clientAddress) {
        if (token == null || token.isBlank()) {
            throw new BusinessException(ErrorCode.CAPTCHA_REQUIRED);
        }
        String body = "secret=" + encode(properties.secretKey()) + "&response=" + encode(token)
                + (clientAddress == null ? "" : "&remoteip=" + encode(clientAddress));
        HttpRequest request = HttpRequest.newBuilder(SITEVERIFY)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofSeconds(8))
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[ANTI-ROBOT] Verification interrompue : la connexion est laissee passer");
            return;
        } catch (Exception e) {
            log.warn("[ANTI-ROBOT] Cloudflare injoignable ({}) : la connexion est laissee passer",
                    e.getMessage());
            return;
        }

        if (response.statusCode() != 200) {
            log.warn("[ANTI-ROBOT] Cloudflare a repondu {} : la connexion est laissee passer",
                    response.statusCode());
            return;
        }
        if (!SUCCESS.matcher(response.body()).find()) {
            log.info("[ANTI-ROBOT] Jeton refuse par Cloudflare");
            throw new BusinessException(ErrorCode.CAPTCHA_INVALID);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
