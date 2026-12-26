package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.LimitesMontants;
import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.service.ParametresGenerauxService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(Routes.SETTINGS)
@CrossOrigin(origins = "*")
public class ParametresController {

    @Autowired
    private ParametresGenerauxService service;

    @GetMapping
    public ResponseEntity<ParametresGeneraux> getParametres() {
        return ResponseEntity.ok(service.getParametres());
    }

    @PutMapping
    public ResponseEntity<ParametresGeneraux> updateParametres(@Valid @RequestBody ParametresGeneraux parametres) {
        return ResponseEntity.ok(service.updateParametres(parametres));
    }

    /** Bornes des montants, lues par l'application pour guider la saisie (tâche T6). */
    @GetMapping("/limites")
    public ResponseEntity<LimitesMontants> getLimites() {
        return ResponseEntity.ok(LimitesMontants.de(service.getParametres()));
    }

    @GetMapping("/montant-inscription")
    public ResponseEntity<java.math.BigDecimal> getMontantInscription() {
        return ResponseEntity.ok(service.getParametres().getMontantInscription());
    }

    @GetMapping("/montant-solidarite")
    public ResponseEntity<java.math.BigDecimal> getMontantSolidarite() {
        return ResponseEntity.ok(service.getParametres().getMontantSolidarite());
    }
}
