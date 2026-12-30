package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.CreateMembreRequest;
import com.mutuelle.api.dto.ChangerLangueRequest;
import com.mutuelle.api.dto.ModifierMotDePasseRequest;
import com.mutuelle.api.dto.LoginResponse;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.service.MembreService;
import com.mutuelle.api.service.PasswordChangeService;
import com.mutuelle.api.security.RequiresSecurityLevel;
import com.mutuelle.api.security.SecurityLevel;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(Routes.MEMBERS)
@CrossOrigin(origins = "*")
public class MembreController {

    @Autowired
    private MembreService membreService;

    @Autowired
    private Messages messages;

    @Autowired
    private PasswordChangeService passwordChangeService;

    @GetMapping
    public ResponseEntity<List<Membre>> getAllMembres() {
        return ResponseEntity.ok(membreService.getAllMembres());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Membre> getMembreById(@PathVariable String id) {
        return membreService.getMembreById(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PutMapping("/{id}")
    public ResponseEntity<Membre> updateMembre(@PathVariable String id, @Valid @RequestBody Membre membre) {
        Membre updated = membreService.updateMembre(id, membre);
        return ResponseEntity.ok(updated);
    }

    @PostMapping
    public ResponseEntity<?> enregistrerMembre(@Valid @RequestBody CreateMembreRequest request) {
        Membre created = membreService.enregistrerMembre(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** Langue dans laquelle écrire au membre hors demande : courriels, notifications (T2). */
    @PostMapping("/{id}/langue")
    public ResponseEntity<Membre> changerLangue(@PathVariable String id,
                                               @Valid @RequestBody ChangerLangueRequest request) {
        return ResponseEntity.ok(membreService.changerLangue(id, request.getLangue()));
    }

    /**
     * De quoi écrire au secrétaire général pour demander la réactivation de son compte (T20).
     *
     * <p>Il n'y a pas de messagerie dans l'application, et c'est un choix : l'application ouvre le
     * logiciel de courrier du téléphone avec un objet et un texte déjà écrits, que la personne
     * modifie si elle veut. Le membre lui-même ou le bureau peuvent l'obtenir.</p>
     */
    @GetMapping("/{id}/reactivation")
    public ResponseEntity<Map<String, String>> messageDeReactivation(@PathVariable String id) {
        return ResponseEntity.ok(membreService.messageDeReactivation(id));
    }

    /**
     * Mot de passe provisoire attribué par le secrétaire général (tâche T10).
     *
     * <p>Pour les membres dont l'adresse n'est pas vérifiée : ils ne peuvent recevoir aucun
     * code, et sans cette porte ils resteraient dehors. Le mot de passe provisoire est renvoyé
     * <b>une seule fois</b>, dans cette réponse : il n'est conservé nulle part, et le
     * secrétaire général le transmet de vive voix. Le membre devra le remplacer à sa
     * connexion — {@code doitChangerMotDePasse} le dit à l'application.</p>
     */
    /**
     * Rouvre un compte bloqué après une opération contestée (tâche T11).
     *
     * <p>Réservé au trésorier et au président : ce sont eux que la contestation prévient, et
     * c'est à eux de dire que l'incident est traité. Aucun délai ne lève ce blocage tout seul,
     * contrairement au verrouillage après mots de passe faux.</p>
     */
    @PostMapping("/{id}/debloquer")
    public ResponseEntity<Map<String, Object>> debloquerCompte(@PathVariable String id) {
        membreService.debloquerCompte(id);
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("message", messages.text("success.compteDebloque"));
        return ResponseEntity.ok(corps);
    }

    @PostMapping("/{id}/reinitialiser-mot-de-passe")
    public ResponseEntity<Map<String, Object>> reinitialiserMotDePasse(@PathVariable String id) {
        String provisoire = passwordChangeService.reinitialiserParLeBureau(id);
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("message", messages.text("success.motDePasseProvisoire"));
        corps.put("motDePasseProvisoire", provisoire);
        return ResponseEntity.ok(corps);
    }

    @PostMapping("/{id}/modifier-mot-de-passe")
    public ResponseEntity<?> modifierMotDePasse(@PathVariable String id, @Valid @RequestBody ModifierMotDePasseRequest request) {
        Membre updated = membreService.modifierMotDePasse(
                id, request.getNouveauMotDePasse(), request.getAncienMotDePasse());
        return ResponseEntity.ok(LoginResponse.builder()
                .success(true)
                .message(messages.text("success.passwordChanged"))
                .data(updated)
                .build());
    }
}
