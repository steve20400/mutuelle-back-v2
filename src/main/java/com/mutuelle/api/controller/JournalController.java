package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.LigneJournal;
import com.mutuelle.api.repository.LigneJournalRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lecture du journal des opérations (tâche T13).
 *
 * <p><b>Président et commissaire aux comptes uniquement</b>, et en lecture seule :
 * {@code SecurityConfig} n'ouvre que le GET, et la base refuse de toute façon toute modification
 * de ces lignes. C'est la raison d'être du journal : le commissaire aux comptes doit pouvoir
 * contrôler le bureau sans dépendre de ce que le bureau veut bien lui montrer — y compris sans
 * dépendre du secrétaire général, qui n'y a volontairement pas accès.</p>
 *
 * <p>Il n'existe <b>aucune route d'écriture ni de suppression</b> : le journal se remplit depuis
 * les services, au moment où les opérations se font.</p>
 */
@RestController
@RequestMapping(Routes.JOURNAL)
@CrossOrigin(origins = "*")
public class JournalController {

    private final LigneJournalRepository journal;

    public JournalController(LigneJournalRepository journal) {
        this.journal = journal;
    }

    /**
     * Les lignes du journal, de la plus récente à la plus ancienne.
     *
     * @param depuis   premier jour inclus (aaaa-mm-jj), facultatif
     * @param jusqua   dernier jour inclus (aaaa-mm-jj), facultatif — la journée entière est prise
     * @param action   un seul type d'action, facultatif
     * @param membreId le membre concerné, facultatif
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> lister(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate depuis,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate jusqua,
            @RequestParam(required = false) ActionJournal action,
            @RequestParam(required = false) String membreId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int taille) {

        // Le dernier jour est pris en entier : « jusqu'au 27 » doit inclure le 27 au soir, et non
        // s'arrêter à minuit, ce que personne n'attend d'un filtre par date.
        LocalDateTime debut = depuis == null ? null : depuis.atStartOfDay();
        LocalDateTime fin = jusqua == null ? null : jusqua.atTime(LocalTime.MAX);

        Page<LigneJournal> trouvees = journal.findAll(
                LigneJournalRepository.filtre(debut, fin, action, membreId),
                PageRequest.of(Math.max(0, page), Math.clamp(taille, 1, 200),
                        Sort.by(Sort.Direction.DESC, "dateAction")));

        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("total", trouvees.getTotalElements());
        corps.put("page", trouvees.getNumber());
        corps.put("pages", trouvees.getTotalPages());
        corps.put("lignes", trouvees.getContent());
        return ResponseEntity.ok(corps);
    }

    /**
     * La liste des actions possibles, pour que l'écran construise son filtre sans la recopier.
     * Une liste recopiée dans l'application se désaccorde à la première action ajoutée.
     */
    @GetMapping("/actions")
    public ResponseEntity<List<String>> actions() {
        return ResponseEntity.ok(Arrays.stream(ActionJournal.values()).map(Enum::name).toList());
    }
}
