package com.mutuelle.api.controller;

import com.mutuelle.api.dto.MotifRefusRequest;
import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.RemboursementRequest;
import com.mutuelle.api.entity.Remboursement;
import com.mutuelle.api.service.RemboursementService;
import com.mutuelle.api.security.RequiresSecurityLevel;
import com.mutuelle.api.security.SecurityLevel;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(Routes.REPAYMENTS)
@CrossOrigin(origins = "*")
public class RemboursementController {

    @Autowired
    private RemboursementService remboursementService;

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping
    public ResponseEntity<?> demanderRemboursement(@Valid @RequestBody RemboursementRequest request) {
        Remboursement remboursement = remboursementService.demanderRemboursement(request.getPretId(), request.getMontant(), request.choixDePaiement());
        return ResponseEntity.status(HttpStatus.CREATED).body(remboursement);
    }

    @GetMapping("/en-attente")
    public ResponseEntity<List<Remboursement>> obtenirRemboursementsEnAttente() {
        return ResponseEntity.ok(remboursementService.obtenirRemboursementsEnAttente());
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/{id}/valider")
    public ResponseEntity<?> validerRemboursement(@PathVariable String id) {
        Remboursement remboursement = remboursementService.validerRemboursement(id);
        return ResponseEntity.ok(remboursement);
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/{id}/refuser")
    public ResponseEntity<?> refuserRemboursement(@PathVariable String id,
                                                  @Valid @RequestBody MotifRefusRequest motif) {
        Remboursement remboursement = remboursementService.refuserRemboursement(id, motif.getMotif());
        return ResponseEntity.ok(remboursement);
    }
}
