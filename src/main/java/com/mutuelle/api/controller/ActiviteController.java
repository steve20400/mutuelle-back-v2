package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.entity.LigneJournalSecurite;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.LigneJournalSecuriteRepository;
import com.mutuelle.api.security.CurrentAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * « Mon compte → Activité de connexion » : le journal de sécurité du compte connecté (tâche T13).
 *
 * <p>Il porte <b>toujours</b> sur le compte du jeton, et aucun paramètre ne permet d'en désigner
 * un autre : ni un membre, ni même le bureau ne peut lire l'activité de quelqu'un d'autre. C'est
 * la contrepartie du choix de séparer les deux journaux — les connexions d'une personne et ses
 * changements de mot de passe ne regardent qu'elle.</p>
 */
@RestController
@RequestMapping(Routes.AUTH + "/activite")
@CrossOrigin(origins = "*")
public class ActiviteController {

    private final LigneJournalSecuriteRepository journal;
    private final CurrentAccount currentAccount;

    public ActiviteController(LigneJournalSecuriteRepository journal, CurrentAccount currentAccount) {
        this.journal = journal;
        this.currentAccount = currentAccount;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> monActivite(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int taille) {

        String compteId = currentAccount.subject()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        TypeCompte typeCompte = currentAccount.isMember() ? TypeCompte.MEMBRE : TypeCompte.POSTE;

        Page<LigneJournalSecurite> trouvees = journal.findByTypeCompteAndCompteIdOrderByDateActionDesc(
                typeCompte, compteId, PageRequest.of(Math.max(0, page), Math.clamp(taille, 1, 100)));

        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("total", trouvees.getTotalElements());
        corps.put("page", trouvees.getNumber());
        corps.put("pages", trouvees.getTotalPages());
        corps.put("lignes", trouvees.getContent());
        return ResponseEntity.ok(corps);
    }
}
