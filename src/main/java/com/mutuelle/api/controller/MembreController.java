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
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(Routes.MEMBERS)
@CrossOrigin(origins = "*")
public class MembreController {

    @Autowired
    private MembreService membreService;

    @Autowired
    private Messages messages;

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
