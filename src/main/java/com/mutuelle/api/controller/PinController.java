package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.ChangerPinRequest;
import com.mutuelle.api.dto.PinRequest;
import com.mutuelle.api.dto.ReinitialiserPinRequest;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.service.JwtService;
import com.mutuelle.api.service.PinService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Code secret du compte (tâche T4).
 *
 * <p>Toutes ces routes exigent un jeton de connexion : le code est celui du compte
 * connecté, membre ou poste du bureau. Elles ne disent jamais quel compte est visé — il
 * vient du jeton — ce qui évite qu'on vienne essayer des codes sur le compte d'un autre.</p>
 */
@RestController
@RequestMapping(Routes.AUTH + "/pin")
@CrossOrigin(origins = "*")
public class PinController {

    private final PinService pinService;
    private final Messages messages;

    public PinController(PinService pinService, Messages messages) {
        this.pinService = pinService;
        this.messages = messages;
    }

    /** L'application demande au démarrage s'il faut créer le code ou le saisir. */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok(Map.of("hasPin", pinService.hasPin()));
    }

    /** Premier choix du code. */
    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody PinRequest request) {
        pinService.create(request.getPin());
        return ResponseEntity.ok(confirmation("success.pinCreated"));
    }

    /**
     * Vérification du code. Renvoie un jeton court qui prouve la vérification : les
     * opérations sensibles (tâches T5 et T11) le réclameront dans l'en-tête
     * {@code X-Pin-Token}. Il ne remplace jamais le jeton de connexion.
     */
    @PostMapping("/verify")
    public ResponseEntity<Map<String, Object>> verify(@Valid @RequestBody PinRequest request) {
        String pinToken = pinService.verify(request.getPin());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pinToken", pinToken);
        body.put("expiresIn", JwtService.PIN_TOKEN_TTL.toSeconds());
        return ResponseEntity.ok(body);
    }

    /** Changement du code : l'ancien est exigé. */
    @PostMapping("/change")
    public ResponseEntity<Map<String, Object>> change(@Valid @RequestBody ChangerPinRequest request) {
        pinService.change(request.getCurrentPin(), request.getNewPin());
        return ResponseEntity.ok(confirmation("success.pinChanged"));
    }

    /** Code oublié : le mot de passe du compte prend le relais. */
    @PostMapping("/reset")
    public ResponseEntity<Map<String, Object>> reset(@Valid @RequestBody ReinitialiserPinRequest request) {
        pinService.reset(request.getPassword(), request.getNewPin());
        return ResponseEntity.ok(confirmation("success.pinChanged"));
    }

    private Map<String, Object> confirmation(String key) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", messages.text(key));
        return body;
    }
}
