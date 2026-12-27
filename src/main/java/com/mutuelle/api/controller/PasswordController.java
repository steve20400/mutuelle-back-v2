package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.ConfirmationChangementMotDePasseRequest;
import com.mutuelle.api.dto.DemandeChangementMotDePasseRequest;
import com.mutuelle.api.dto.MotDePasseOublieRequest;
import com.mutuelle.api.dto.ReinitialisationMotDePasseRequest;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.service.PasswordChangeService;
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
 * Changer son mot de passe, ou le retrouver quand il est oublié (tâche T10).
 *
 * <p>Les deux premières routes demandent un jeton : elles portent sur le compte connecté, et
 * commencent par vérifier son mot de passe actuel. Les deux dernières sont ouvertes — quelqu'un
 * qui a oublié son mot de passe ne peut évidemment pas se connecter pour le dire.</p>
 *
 * <p><b>La réponse de {@code /forgot} est toujours la même</b>, que le compte existe ou non, que
 * son adresse soit vérifiée ou non, et même quand le quota horaire est épuisé. Toute différence
 * donnerait à qui essaie des adresses au hasard la liste de celles qui sont inscrites.</p>
 */
@RestController
@RequestMapping(Routes.AUTH + "/password")
@CrossOrigin(origins = "*")
public class PasswordController {

    private final PasswordChangeService service;
    private final Messages messages;

    public PasswordController(PasswordChangeService service, Messages messages) {
        this.service = service;
        this.messages = messages;
    }

    /** Vérifie le mot de passe actuel et envoie un code à l'adresse du compte. */
    @PostMapping("/change-request")
    public ResponseEntity<Map<String, Object>> demanderLeChangement(
            @Valid @RequestBody DemandeChangementMotDePasseRequest request) {
        service.demanderLeChangement(request.getMotDePasseActuel());
        return ResponseEntity.ok(confirmation("success.codeEnvoye"));
    }

    /** Vérifie le code et écrit le nouveau mot de passe. Toutes les sessions se ferment. */
    @PostMapping("/change-confirm")
    public ResponseEntity<Map<String, Object>> confirmerLeChangement(
            @Valid @RequestBody ConfirmationChangementMotDePasseRequest request) {
        service.confirmerLeChangement(request.getCode(), request.getNouveauMotDePasse());
        return ResponseEntity.ok(confirmation("success.motDePasseChange"));
    }

    /**
     * Envoie un code à l'adresse du compte, s'il existe. Répond toujours 200 et toujours la
     * même phrase : c'est voulu, et c'est la seule façon de ne pas révéler qui est inscrit.
     */
    @PostMapping("/forgot")
    public ResponseEntity<Map<String, Object>> oublie(@Valid @RequestBody MotDePasseOublieRequest request) {
        service.oublie(request.typeCompteOuMembre(), request.getLogin());
        return ResponseEntity.ok(confirmation("success.motDePasseOublie"));
    }

    /** Vérifie le code reçu par courriel et écrit le nouveau mot de passe. */
    @PostMapping("/reset")
    public ResponseEntity<Map<String, Object>> reinitialiser(
            @Valid @RequestBody ReinitialisationMotDePasseRequest request) {
        service.reinitialiser(request.typeCompteOuMembre(), request.getLogin(),
                request.getCode(), request.getNouveauMotDePasse());
        return ResponseEntity.ok(confirmation("success.motDePasseChange"));
    }

    private Map<String, Object> confirmation(String cle) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("message", messages.text(cle));
        return corps;
    }
}
