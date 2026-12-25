package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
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

    @GetMapping("/montant-inscription")
    public ResponseEntity<java.math.BigDecimal> getMontantInscription() {
        return ResponseEntity.ok(service.getParametres().getMontantInscription());
    }

    @GetMapping("/montant-solidarite")
    public ResponseEntity<java.math.BigDecimal> getMontantSolidarite() {
        return ResponseEntity.ok(service.getParametres().getMontantSolidarite());
    }
}
