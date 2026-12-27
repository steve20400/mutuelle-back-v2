package com.mutuelle.api.controller;

import com.mutuelle.api.config.CaptchaProperties;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Page du contrôle anti-robot, servie par notre propre serveur (tâche T7).
 *
 * <p>Cloudflare Turnstile n'accepte que les domaines déclarés dans son tableau de bord.
 * L'application ne peut donc pas afficher le widget depuis un fichier local : elle ouvre
 * cette page dans une vue web, et la page lui renvoie le jeton obtenu.</p>
 *
 * <p>La page est volontairement minuscule et sans dépendance : un script Cloudflare, une
 * case, et un appel à {@code window.ReactNativeWebView.postMessage} pour rendre le jeton.
 * Elle est publique — c'est une page de connexion, elle doit l'être — et ne contient que la
 * clé <i>publique</i>.</p>
 */
@RestController
public class CaptchaController {

    private final CaptchaProperties properties;

    public CaptchaController(CaptchaProperties properties) {
        this.properties = properties;
    }

    @GetMapping(value = "/captcha", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> page() {
        String siteKey = properties.siteKey() == null ? "" : properties.siteKey();
        if (siteKey.isBlank()) {
            // Aucune clé : on le dit clairement plutôt que d'afficher une case morte.
            return ResponseEntity.ok("""
                    <!doctype html><html lang="fr"><head><meta charset="utf-8">
                    <meta name="viewport" content="width=device-width,initial-scale=1">
                    <title>Verification</title></head>
                    <body style="font-family:system-ui;padding:24px;text-align:center">
                    <p>La verification anti-robot n'est pas encore configuree sur ce serveur.</p>
                    </body></html>""");
        }
        return ResponseEntity.ok("""
                <!doctype html>
                <html lang="fr">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width,initial-scale=1">
                  <title>Verification</title>
                  <script src="https://challenges.cloudflare.com/turnstile/v0/api.js" async defer></script>
                  <style>
                    body { font-family: system-ui, sans-serif; margin: 0; padding: 24px;
                           display: flex; flex-direction: column; align-items: center; gap: 16px; }
                    p { color: #374151; text-align: center; margin: 0; }
                  </style>
                </head>
                <body>
                  <p>Confirmez que vous n'etes pas un robot.</p>
                  <div class="cf-turnstile" data-sitekey="%s" data-callback="renvoyer"
                       data-error-callback="echec" data-expired-callback="echec"
                       data-language="auto"></div>
                  <script>
                    // Le jeton remonte a l'application, qui l'ajoute au corps de la connexion.
                    function renvoyer(token) {
                      if (window.ReactNativeWebView) window.ReactNativeWebView.postMessage(token);
                    }
                    function echec() {
                      if (window.ReactNativeWebView) window.ReactNativeWebView.postMessage('');
                    }
                  </script>
                </body>
                </html>""".formatted(siteKey));
    }
}
