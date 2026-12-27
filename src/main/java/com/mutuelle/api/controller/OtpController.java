package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.service.OtpService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Code de confirmation envoyé par courriel avant une opération sensible (tâche T11).
 *
 * <p>L'application appelle cette route quand le serveur lui a répondu {@code OTP_REQUIRED},
 * puis renvoie l'opération avec le code dans l'en-tête {@code X-Otp-Code}. Le code porte sur le
 * compte du jeton : on n'en demande pas pour quelqu'un d'autre.</p>
 */
@RestController
@RequestMapping(Routes.AUTH + "/otp")
@CrossOrigin(origins = "*")
public class OtpController {

    private final OtpService otp;
    private final Messages messages;

    public OtpController(OtpService otp, Messages messages) {
        this.otp = otp;
        this.messages = messages;
    }

    /** Envoie un code à l'adresse du compte. En redemander un annule le précédent. */
    @PostMapping("/send-code")
    public ResponseEntity<Map<String, Object>> envoyerLeCode() {
        otp.envoyerLeCode();
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("message", messages.text("success.codeEnvoye"));
        return ResponseEntity.ok(corps);
    }
}
