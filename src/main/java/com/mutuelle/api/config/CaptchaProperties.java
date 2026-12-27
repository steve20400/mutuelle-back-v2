package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages du contrôle anti-robot Cloudflare Turnstile (tâche T7).
 *
 * @param mode      {@code off} n'exige rien ; {@code after-failure} exige le contrôle après
 *                  un premier mot de passe faux sur ce compte, ce qui est le plus agréable ;
 *                  {@code always} l'exige à chaque connexion, si l'enseignant le demande.
 *                  Quel que soit le mode, rien n'est exigé tant qu'aucune clé n'est
 *                  configurée : sans clé, le serveur ne peut rien vérifier et refuserait
 *                  tout le monde.
 * @param siteKey   clé publique, insérée dans la page du widget servie par le serveur.
 * @param secretKey clé secrète, utilisée pour vérifier le jeton auprès de Cloudflare.
 *                  À créer dans un compte Cloudflare et à saisir dans l'hébergeur.
 */
@ConfigurationProperties(prefix = "security.captcha")
public record CaptchaProperties(String mode, String siteKey, String secretKey) {

    public static final String OFF = "off";
    public static final String AFTER_FAILURE = "after-failure";
    public static final String ALWAYS = "always";

    /** Vrai seulement si une clé secrète est configurée : sans elle, rien n'est vérifiable. */
    public boolean configured() {
        return secretKey != null && !secretKey.isBlank();
    }

    public boolean always() {
        return configured() && ALWAYS.equalsIgnoreCase(mode);
    }

    public boolean afterFailure() {
        return configured() && AFTER_FAILURE.equalsIgnoreCase(mode);
    }
}
