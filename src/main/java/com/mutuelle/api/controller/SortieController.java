package com.mutuelle.api.controller;

import com.mutuelle.api.dto.MotifRefusRequest;
import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.DemandeAideRequest;
import com.mutuelle.api.dto.DemandePretRequest;
import com.mutuelle.api.dto.DemandeRetraitRequest;
import com.mutuelle.api.dto.EligibilityResponse;
import com.mutuelle.api.dto.SoldeTotalResponse;
import com.mutuelle.api.entity.ParametresAide;
import com.mutuelle.api.entity.Pret;
import com.mutuelle.api.entity.Sortie;
import com.mutuelle.api.service.SortieService;
import com.mutuelle.api.security.RequiresSecurityLevel;
import com.mutuelle.api.security.SecurityLevel;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

@RestController
@RequestMapping(Routes.API)
@CrossOrigin(origins = "*")
public class SortieController {

    @Autowired
    private SortieService sortieService;

    @GetMapping("/membres/{membreId}/solde-total")
    public ResponseEntity<SoldeTotalResponse> obtenirSoldeTotal(@PathVariable String membreId) {
        SoldeTotalResponse response = sortieService.obtenirSoldeTotal(membreId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/membres/{membreId}/sorties")
    public ResponseEntity<List<Sortie>> obtenirSortiesDuMembre(@PathVariable String membreId) {
        return ResponseEntity.ok(sortieService.obtenirSortiesDuMembre(membreId));
    }

    @GetMapping("/membres/{membreId}/prets")
    public ResponseEntity<List<Pret>> obtenirPretsDuMembre(@PathVariable String membreId) {
        return ResponseEntity.ok(sortieService.obtenirPretsDuMembre(membreId));
    }

    @GetMapping("/membres/{membreId}/eligible-aide")
    public ResponseEntity<EligibilityResponse> verifierEligibiliteAide(@PathVariable String membreId) {
        EligibilityResponse response = sortieService.verifierEligibiliteAide(membreId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/membres/{membreId}/eligible-pret")
    public ResponseEntity<EligibilityResponse> verifierEligibilitePret(@PathVariable String membreId) {
        EligibilityResponse response = sortieService.verifierEligibilitePret(membreId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/sorties")
    public ResponseEntity<List<Sortie>> obtenirToutesSorties() {
        return ResponseEntity.ok(sortieService.obtenirToutesSorties());
    }

    @GetMapping("/sorties/en-attente-sg")
    public ResponseEntity<List<Sortie>> obtenirSortiesEnAttenteSg() {
        return ResponseEntity.ok(sortieService.obtenirSortiesEnAttenteSg());
    }

    @GetMapping("/sorties/en-attente-tr")
    public ResponseEntity<List<Sortie>> obtenirSortiesEnAttenteTr() {
        return ResponseEntity.ok(sortieService.obtenirSortiesEnAttenteTr());
    }

    @RequiresSecurityLevel(SecurityLevel.SENSITIVE_OPERATION)
    @PostMapping("/sorties/demande-pret")
    public ResponseEntity<?> demanderPret(@Valid @RequestBody DemandePretRequest request) {
        Sortie sortie = sortieService.demanderPret(request.getMembreId(), request.getMontant(), request.choixDePaiement());
        return ResponseEntity.ok(sortie);
    }

    @RequiresSecurityLevel(SecurityLevel.SENSITIVE_OPERATION)
    @PostMapping("/sorties/demande-retrait")
    public ResponseEntity<?> demanderRetrait(@Valid @RequestBody DemandeRetraitRequest request) {
        Sortie sortie = sortieService.demanderRetrait(request.getMembreId(), request.getMontant(), request.choixDePaiement());
        return ResponseEntity.ok(sortie);
    }

    @RequiresSecurityLevel(SecurityLevel.SENSITIVE_OPERATION)
    @PostMapping("/sorties/demande-aide")
    public ResponseEntity<?> demanderAide(@Valid @RequestBody DemandeAideRequest request) {
        Sortie sortie = sortieService.demanderAide(request.getMembreId(), request.getTypeAide(), request.choixDePaiement());
        return ResponseEntity.ok(sortie);
    }

    /** Annulation par le membre lui-même, tant qu'aucun niveau n'a tranché (tâche T15). */
    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/sorties/{id}/annuler")
    public ResponseEntity<Map<String, Object>> annulerSortie(@PathVariable String id) {
        Sortie annulee = sortieService.annulerSortie(id);
        // L'opération elle-même n'est pas renvoyée : son membre est chargé à la demande
        // (« lazy ») et la session est fermée avant l'écriture de la réponse
        // (spring.jpa.open-in-view=false). La sérialiser échouerait — c'est exactement ce qui
        // est arrivé à la première version de cette route. L'application recharge la liste de
        // toute façon, et le flux temps réel l'y invite (tâche T12).
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("id", annulee.getId());
        corps.put("statut", annulee.getStatut().name());
        return ResponseEntity.ok(corps);
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/sorties/{id}/accepter-sg")
    public ResponseEntity<?> accepterSg(@PathVariable String id) {
        Sortie sortie = sortieService.accepterSg(id);
        return ResponseEntity.ok(sortie);
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/sorties/{id}/refuser-sg")
    public ResponseEntity<?> refuserSg(@PathVariable String id,
                                      @Valid @RequestBody MotifRefusRequest motif) {
        Sortie sortie = sortieService.refuserSg(id, motif.getMotif());
        return ResponseEntity.ok(sortie);
    }

    @RequiresSecurityLevel(SecurityLevel.SENSITIVE_OPERATION)
    @PostMapping("/sorties/{id}/accepter-tr")
    public ResponseEntity<?> accepterTr(@PathVariable String id) {
        Sortie sortie = sortieService.accepterTr(id);
        return ResponseEntity.ok(sortie);
    }

    @RequiresSecurityLevel(SecurityLevel.OPERATION)
    @PostMapping("/sorties/{id}/refuser-tr")
    public ResponseEntity<?> refuserTr(@PathVariable String id,
                                      @Valid @RequestBody MotifRefusRequest motif) {
        Sortie sortie = sortieService.refuserTr(id, motif.getMotif());
        return ResponseEntity.ok(sortie);
    }

    @PostMapping("/sorties/{id}/confirmer-membre")
    public ResponseEntity<?> confirmerMembre(@PathVariable String id) {
        Sortie sortie = sortieService.confirmerMembre(id);
        return ResponseEntity.ok(sortie);
    }
}
