package com.mutuelle.api.controller;

import com.mutuelle.api.dto.MotifRefusRequest;
import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.DemandeInscriptionRequest;
import com.mutuelle.api.dto.DemandeSolidariteRequest;
import com.mutuelle.api.dto.DemandeEpargneRequest;
import com.mutuelle.api.entity.RaisonVersement;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.entity.Versement;
import com.mutuelle.api.service.VersementService;
import com.mutuelle.api.security.RequiresSecurityLevel;
import com.mutuelle.api.security.SecurityLevel;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(Routes.PAYMENTS)
@CrossOrigin(origins = "*")
public class VersementController {

    @Autowired
    private VersementService versementService;

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/inscription")
    public ResponseEntity<?> demanderInscription(@Valid @RequestBody DemandeInscriptionRequest request) {
        Versement versement = versementService.demanderInscription(request.getMembreId(), request.getMontant());
        return ResponseEntity.status(HttpStatus.CREATED).body(versement);
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/solidarite")
    public ResponseEntity<?> demanderSolidarite(@Valid @RequestBody DemandeSolidariteRequest request) {
        Versement versement = versementService.demanderSolidarite(request.getMembreId(), request.getMontant());
        return ResponseEntity.status(HttpStatus.CREATED).body(versement);
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/epargne")
    public ResponseEntity<?> demanderEpargne(@Valid @RequestBody DemandeEpargneRequest request) {
        Versement versement = versementService.demanderEpargne(request.getMembreId(), request.getMontant());
        return ResponseEntity.status(HttpStatus.CREATED).body(versement);
    }

    @GetMapping
    public ResponseEntity<List<Versement>> obtenirTousVersements(
            @RequestParam(required = false) String raison) {
        if (raison != null && !raison.isBlank()) {
            return ResponseEntity.ok(versementService.obtenirVersementsParRaison(parseRaison(raison)));
        }
        return ResponseEntity.ok(versementService.obtenirTousVersements());
    }

    @GetMapping("/membre/{membreId}")
    public ResponseEntity<List<Versement>> obtenirVersementsDuMembre(
            @PathVariable String membreId,
            @RequestParam(required = false) String raison) {
        if (raison != null && !raison.isBlank()) {
            return ResponseEntity.ok(
                    versementService.obtenirVersementsDuMembreParRaison(membreId, parseRaison(raison)));
        }
        return ResponseEntity.ok(versementService.obtenirVersementsDuMembre(membreId));
    }

    @GetMapping("/en-attente")
    public ResponseEntity<List<Versement>> obtenirVersementsEnAttente() {
        return ResponseEntity.ok(versementService.obtenirVersementsEnAttente());
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/{id}/accepter")
    public ResponseEntity<?> accepterVersement(@PathVariable String id) {
        Versement versement = versementService.accepterVersement(id);
        return ResponseEntity.ok(versement);
    }

    /** Annulation par le membre lui-même, tant que le trésorier n'a pas validé (tâche T15). */
    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/{id}/annuler")
    public ResponseEntity<?> annulerVersement(@PathVariable String id) {
        return ResponseEntity.ok(versementService.annulerVersement(id));
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/{id}/refuser")
    public ResponseEntity<?> refuserVersement(@PathVariable String id,
                                              @Valid @RequestBody MotifRefusRequest motif) {
        Versement versement = versementService.refuserVersement(id, motif.getMotif());
        return ResponseEntity.ok(versement);
    }

    /** Une raison inconnue est une demande mal formée, et non une erreur interne. */
    private static RaisonVersement parseRaison(String raison) {
        try {
            return RaisonVersement.valueOf(raison.trim().toLowerCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.MALFORMED_REQUEST);
        }
    }
}
