package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.LoginResponse;
import com.mutuelle.api.entity.Pret;
import com.mutuelle.api.entity.Remboursement;
import com.mutuelle.api.service.RemboursementService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.mutuelle.api.error.Messages;

import com.mutuelle.api.service.ReminderScheduler;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(Routes.LOANS)
@CrossOrigin(origins = "*")
public class PretController {

    @Autowired
    private RemboursementService remboursementService;

    @Autowired
    private Messages messages;

    @Autowired
    private ReminderScheduler rappels;

    @GetMapping
    public ResponseEntity<List<Pret>> obtenirTousPrets() {
        return ResponseEntity.ok(remboursementService.obtenirTousPrets());
    }

    @GetMapping("/{id}/remboursements")
    public ResponseEntity<List<Remboursement>> obtenirRemboursementsDuPret(@PathVariable String id) {
        return ResponseEntity.ok(remboursementService.obtenirRemboursementsDuPret(id));
    }

    /**
     * Vérification des échéances, lancée à la main par le bureau. Elle déclenche aussi les
     * rappels du jour (tâche T8), qui partent normalement tous les matins à 8 h : sans cela,
     * on ne pourrait les montrer en démonstration qu'en attendant le lendemain.
     */
    @PostMapping("/verifier-echeances")
    public ResponseEntity<?> verifierEcheances() {
        var result = remboursementService.verifierEcheancesEtNotifierDetail();
        Map<String, Object> corps = new LinkedHashMap<>(result);
        corps.put("rappelsEnvoyes", rappels.declencherMaintenant());
        return ResponseEntity.ok(corps);
    }

    @PostMapping("/{id}/appliquer-penalite")
    public ResponseEntity<?> appliquerPenalite(@PathVariable String id) {
        remboursementService.appliquerPenalite(id);
        return ResponseEntity.ok(LoginResponse.builder()
                .success(true)
                .message(messages.text("success.penaltyApplied"))
                .build());
    }
}
