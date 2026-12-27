package com.mutuelle.api.service;

import com.mutuelle.api.config.CaptchaProperties;
import com.mutuelle.api.entity.LockableAccount;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PosteRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Décide si la connexion doit passer par le contrôle anti-robot (tâche T7).
 *
 * <p>Trois comportements, réglés par {@code SECURITY_CAPTCHA_MODE} :</p>
 * <ul>
 *   <li>{@code off} — rien n'est demandé. C'est l'état tant qu'aucune clé Cloudflare n'est
 *       configurée, car sans clé le serveur ne peut rien vérifier.</li>
 *   <li>{@code after-failure} — le contrôle n'apparaît qu'après un premier mot de passe faux
 *       sur ce compte. C'est le plus agréable : un membre qui tape juste du premier coup ne
 *       voit jamais de case à cocher.</li>
 *   <li>{@code always} — à chaque connexion, si l'enseignant le demande.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class CaptchaGuard {

    private final CaptchaProperties properties;
    private final CaptchaVerifier verifier;
    private final MembreRepository membreRepository;
    private final PosteRepository posteRepository;

    public CaptchaGuard(CaptchaProperties properties, CaptchaVerifier verifier,
                        MembreRepository membreRepository, PosteRepository posteRepository) {
        this.properties = properties;
        this.verifier = verifier;
        this.membreRepository = membreRepository;
        this.posteRepository = posteRepository;
    }

    /** Contrôle exigé avant une connexion de membre. */
    public void beforeMemberLogin(String login, String captchaToken, HttpServletRequest request) {
        verifyIfNeeded(membreRepository.findByCouriel(login).map(LockableAccount.class::cast),
                captchaToken, request);
    }

    /** Contrôle exigé avant une connexion de poste du bureau. */
    public void beforeBoardLogin(String login, String captchaToken, HttpServletRequest request) {
        verifyIfNeeded(posteRepository.findByLogin(login).map(LockableAccount.class::cast),
                captchaToken, request);
    }

    private void verifyIfNeeded(Optional<LockableAccount> account, String captchaToken,
                                HttpServletRequest request) {
        boolean needed = properties.always()
                || (properties.afterFailure() && account.map(CaptchaGuard::hasFailedBefore).orElse(false));
        if (needed) {
            verifier.verify(captchaToken, clientAddress(request));
        }
    }

    private static boolean hasFailedBefore(LockableAccount account) {
        return account.getFailedLoginAttempts() != null && account.getFailedLoginAttempts() > 0;
    }

    /**
     * Même lecture que la limitation de débit : la dernière valeur de l'en-tête, la seule
     * que notre propre mandataire ait écrite — voir {@code AuthRateLimitFilter} pour le
     * détail. Cloudflare ne s'en sert que pour ses statistiques, mais une adresse inventée
     * fausserait son appréciation.
     */
    private static String clientAddress(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] hops = forwarded.split(",");
            String last = hops[hops.length - 1].trim();
            if (!last.isEmpty()) {
                return last;
            }
        }
        return request.getRemoteAddr();
    }
}
