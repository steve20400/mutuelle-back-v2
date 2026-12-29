package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.InviterRequest;
import com.mutuelle.api.dto.MotifRefusRequest;
import com.mutuelle.api.entity.InvitationInscription;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.repository.InvitationInscriptionRepository;
import com.mutuelle.api.service.InvitationService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Inviter à s'inscrire, et se prononcer sur les fiches remplies (tâche T18).
 *
 * <p>Réservé au secrétaire général par {@code SecurityConfig} : c'est lui qui tient la liste des
 * membres. La personne invitée, elle, remplit sa fiche sur une page web ouverte depuis le lien —
 * elle n'a pas encore de compte, et c'est tout le sujet.</p>
 */
@RestController
@RequestMapping(Routes.MEMBERS + "/invitations")
@CrossOrigin(origins = "*")
public class InvitationController {

    private final InvitationService invitations;
    private final InvitationInscriptionRepository depot;
    private final Messages messages;

    public InvitationController(InvitationService invitations, InvitationInscriptionRepository depot,
                                Messages messages) {
        this.invitations = invitations;
        this.depot = depot;
        this.messages = messages;
    }

    /**
     * Envoie un lien d'inscription à une ou plusieurs adresses.
     *
     * @return pour chaque adresse, ce qui en a été fait : {@code invitee}, {@code deja_membre},
     *         ou {@code courriel_non_parti}. Le secrétaire général doit savoir lesquelles ont
     *         réellement reçu le lien.
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> inviter(@Valid @RequestBody InviterRequest request) {
        Map<String, String> resultat = invitations.inviter(request.getCourriels());
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("message", messages.text("success.invitationsEnvoyees"));
        corps.put("adresses", resultat);
        return ResponseEntity.ok(corps);
    }

    /** Les invitations, éventuellement filtrées par état. */
    @GetMapping
    public ResponseEntity<Map<String, Object>> lister(
            @RequestParam(required = false) InvitationInscription.Statut statut,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int taille) {
        PageRequest pagination = PageRequest.of(Math.max(0, page), Math.clamp(taille, 1, 200));
        Page<InvitationInscription> trouvees = statut == null
                ? depot.findAllByOrderByDateCreationDesc(pagination)
                : depot.findByStatutOrderByDateCreationDesc(statut, pagination);

        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("total", trouvees.getTotalElements());
        corps.put("page", trouvees.getNumber());
        corps.put("pages", trouvees.getTotalPages());
        corps.put("invitations", trouvees.getContent());
        return ResponseEntity.ok(corps);
    }

    /** Valide une fiche remplie : le compte du membre est créé. */
    @PostMapping("/{id}/valider")
    public ResponseEntity<Map<String, Object>> valider(@PathVariable String id) {
        String membreId = invitations.valider(id).getId();
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("message", messages.text("success.inscriptionValidee"));
        corps.put("membreId", membreId);
        return ResponseEntity.ok(corps);
    }

    /** Refuse une fiche, avec motif — comme tout refus depuis la tâche T15. */
    @PostMapping("/{id}/refuser")
    public ResponseEntity<Map<String, Object>> refuser(@PathVariable String id,
                                                       @Valid @RequestBody MotifRefusRequest motif) {
        invitations.refuser(id, motif.getMotif());
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", true);
        corps.put("message", messages.text("success.inscriptionRefusee"));
        return ResponseEntity.ok(corps);
    }
}
