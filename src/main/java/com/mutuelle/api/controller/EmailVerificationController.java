package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.VerifierCourrielRequest;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.service.EmailVerificationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Vérification de l'adresse courriel du compte connecté (tâche T9).
 *
 * <p>Les deux routes portent sur le compte du jeton : on ne demande pas de code pour
 * l'adresse de quelqu'un d'autre, et on n'en vérifie pas une à sa place.</p>
 */
@RestController
@RequestMapping(Routes.AUTH + "/email")
@CrossOrigin(origins = "*")
public class EmailVerificationController {

    private final EmailVerificationService verification;
    private final Messages messages;

    public EmailVerificationController(EmailVerificationService verification, Messages messages) {
        this.verification = verification;
        this.messages = messages;
    }

    /** Envoie un code à l'adresse du compte. En redemander un remplace le précédent. */
    @PostMapping("/send-code")
    public ResponseEntity<Map<String, Object>> envoyerLeCode() {
        verification.envoyerLeCode();
        return ResponseEntity.ok(confirmation("success.codeEnvoye"));
    }

    @PostMapping("/verify")
    public ResponseEntity<Map<String, Object>> verifier(@Valid @RequestBody VerifierCourrielRequest request) {
        verification.verifier(request.getCode());
        return ResponseEntity.ok(confirmation("success.courrielVerifie"));
    }

    private Map<String, Object> confirmation(String cle) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("message", messages.text(cle));
        return corps;
    }
}
