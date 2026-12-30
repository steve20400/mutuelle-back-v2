package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.LancerPaiementRequest;
import com.mutuelle.api.entity.PaiementOperateur;
import com.mutuelle.api.entity.TypeOperation;
import com.mutuelle.api.service.PaiementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Paiement d'une opération par un opérateur de téléphonie (tâche T16).
 *
 * <p>Le membre lance le paiement de sa propre opération ; le bureau peut le faire pour lui, comme
 * pour les autres demandes. Les rappels, eux, sont appelés par l'opérateur et non par une
 * personne : ils sont donc hors jeton de connexion, et un appel sans jeton valable dans son
 * adresse est ignoré sans bruit.</p>
 */
@RestController
@RequestMapping(Routes.OPERATOR_PAYMENTS)
@CrossOrigin(origins = "*")
public class PaiementController {

    private final PaiementService paiements;

    public PaiementController(PaiementService paiements) {
        this.paiements = paiements;
    }

    /**
     * Demande le prélèvement de la somme d'une opération déjà enregistrée.
     *
     * <p>Répond <b>202</b> et non 201 : la demande est reçue, <b>rien n'est payé</b>. Le membre
     * doit encore taper son code sur son téléphone — et l'application doit le dire clairement.</p>
     */
    @PostMapping
    public ResponseEntity<PaiementOperateur> demander(@Valid @RequestBody LancerPaiementRequest demande) {
        PaiementOperateur paiement = paiements.demander(demande.getTypeOperation(), demande.getOperationId(),
                demande.getOperateur(), demande.getNumero());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(paiement);
    }

    /** Où en est ce paiement, d'après l'opérateur lui-même. */
    @GetMapping("/{reference}")
    public ResponseEntity<PaiementOperateur> etat(@PathVariable String reference) {
        return ResponseEntity.ok(paiements.rafraichir(reference));
    }

    /** Les paiements d'une opération, du plus récent au plus ancien. */
    @GetMapping("/operation/{typeOperation}/{operationId}")
    public ResponseEntity<List<PaiementOperateur>> historique(@PathVariable TypeOperation typeOperation,
                                                              @PathVariable String operationId) {
        return ResponseEntity.ok(paiements.historique(typeOperation, operationId));
    }

    /**
     * Rappel de MTN MoMo.
     *
     * <p>Répond toujours 200, même pour un jeton inconnu : un opérateur qui reçoit une erreur
     * recommence pendant des heures, et dire à un appelant inconnu que son jeton est faux ne
     * renseigne que lui. Ce que le rappel annonce n'est jamais cru : il déclenche une
     * interrogation, et c'est elle qui tranche.</p>
     */
    @PostMapping("/rappel/mtn/{jeton}")
    public ResponseEntity<Void> rappelMtn(@PathVariable String jeton) {
        paiements.rappel(jeton);
        return ResponseEntity.ok().build();
    }

    /** Rappel d'Orange Money. Même principe que celui de MTN. */
    @PostMapping("/rappel/orange/{jeton}")
    public ResponseEntity<Void> rappelOrange(@PathVariable String jeton) {
        paiements.rappel(jeton);
        return ResponseEntity.ok().build();
    }
}
