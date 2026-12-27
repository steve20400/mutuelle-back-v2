package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.EnregistrerAppareilRequest;
import com.mutuelle.api.dto.PreferenceNotificationRequest;
import com.mutuelle.api.entity.JetonAppareil;
import com.mutuelle.api.entity.Notification;
import com.mutuelle.api.entity.PreferenceNotification;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.entity.TypeNotification;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.repository.JetonAppareilRepository;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.NotificationRepository;
import com.mutuelle.api.repository.PreferenceNotificationRepository;
import com.mutuelle.api.security.CurrentAccount;
import com.mutuelle.api.service.NotificationEvents;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Centre de notifications, téléphones enregistrés et préférences (tâche T8).
 *
 * <p>Toutes ces routes portent sur le <b>compte connecté</b>, désigné par son jeton : aucune
 * ne prend d'identifiant. On ne peut donc pas lire les notifications de quelqu'un d'autre,
 * ni enregistrer un téléphone sur son compte.</p>
 *
 * <p>Les textes sont composés à la lecture, et non conservés : seul le type et ses valeurs
 * sont en base. Une notification de l'an dernier s'affiche donc dans la langue demandée
 * aujourd'hui.</p>
 */
@RestController
@RequestMapping(Routes.NOTIFICATIONS)
@CrossOrigin(origins = "*")
@Transactional
public class NotificationController {

    private final NotificationRepository notifications;
    private final JetonAppareilRepository appareils;
    private final PreferenceNotificationRepository preferences;
    private final CurrentAccount currentAccount;
    private final Messages messages;
    private final NotificationEvents evenements;
    private final MembreRepository membres;

    public NotificationController(NotificationRepository notifications, JetonAppareilRepository appareils,
                                  PreferenceNotificationRepository preferences,
                                  CurrentAccount currentAccount, Messages messages,
                                  NotificationEvents evenements, MembreRepository membres) {
        this.notifications = notifications;
        this.appareils = appareils;
        this.preferences = preferences;
        this.currentAccount = currentAccount;
        this.messages = messages;
        this.evenements = evenements;
        this.membres = membres;
    }

    // --- Téléphones ---------------------------------------------------------

    /**
     * Enregistre le téléphone, à chaque connexion. Si le jeton est déjà connu d'un autre
     * compte, il lui est retiré : l'appareil a changé de main, et le laisser en place
     * enverrait à son nouveau porteur les notifications du précédent.
     */
    @PostMapping("/devices")
    public ResponseEntity<Void> enregistrerAppareil(@Valid @RequestBody EnregistrerAppareilRequest request) {
        boolean connu = appareils.findByJeton(request.getJeton())
                .filter(existant -> existant.getCompteId().equals(compteCourant()))
                .isPresent();
        JetonAppareil appareil = appareils.findByJeton(request.getJeton())
                .orElseGet(() -> JetonAppareil.builder().jeton(request.getJeton()).build());
        appareil.setTypeCompte(typeCompteCourant());
        appareil.setCompteId(compteCourant());
        if (request.getPlateforme() != null) {
            appareil.setPlateforme(request.getPlateforme());
        }
        if (request.getLangue() != null) {
            appareil.setLangue(request.getLangue());
        }
        appareil.setDateDernierVu(LocalDateTime.now());
        appareils.save(appareil);
        // Premiere fois que ce telephone sert a ce compte : alerte de securite. Elle part
        // apres l'enregistrement, pour que l'appareil la recoive aussi.
        if (!connu) {
            evenements.nouvelAppareil(membreCourant());
        }
        return ResponseEntity.noContent().build();
    }

    /** Déconnexion : le téléphone ne doit plus recevoir les notifications de ce compte. */
    @DeleteMapping("/devices/{jeton}")
    public ResponseEntity<Void> oublierAppareil(@PathVariable String jeton) {
        appareils.findByJeton(jeton)
                .filter(appareil -> appareil.getCompteId().equals(compteCourant()))
                .ifPresent(appareils::delete);
        return ResponseEntity.noContent().build();
    }

    // --- Centre de notifications ---------------------------------------------

    @GetMapping
    public ResponseEntity<Map<String, Object>> lister(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        Page<Notification> trouvees = notifications.findByTypeCompteAndCompteIdOrderByDateCreationDesc(
                typeCompteCourant(), compteCourant(), PageRequest.of(Math.max(0, page), Math.clamp(taille, 1, 100)));
        Locale locale = org.springframework.context.i18n.LocaleContextHolder.getLocale();

        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("total", trouvees.getTotalElements());
        corps.put("nonLues", notifications.countByTypeCompteAndCompteIdAndDateLectureIsNull(
                typeCompteCourant(), compteCourant()));
        corps.put("notifications", trouvees.getContent().stream().map(n -> decrire(n, locale)).toList());
        return ResponseEntity.ok(corps);
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Void> marquerLue(@PathVariable String id) {
        Notification notification = notifications.findById(id)
                .filter(n -> n.getCompteId().equals(compteCourant()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
        if (notification.getDateLecture() == null) {
            notification.setDateLecture(LocalDateTime.now());
            notifications.save(notification);
        }
        return ResponseEntity.noContent().build();
    }

    // --- Préférences ---------------------------------------------------------

    /** Toutes les préférences du compte, les valeurs par défaut comprises. */
    @GetMapping("/preferences")
    public ResponseEntity<List<Map<String, Object>>> preferences() {
        List<PreferenceNotification> enregistrees =
                preferences.findByTypeCompteAndCompteId(typeCompteCourant(), compteCourant());
        List<Map<String, Object>> toutes = java.util.Arrays.stream(TypeNotification.values())
                .map(type -> {
                    PreferenceNotification trouvee = enregistrees.stream()
                            .filter(p -> p.getType() == type).findFirst().orElse(null);
                    Map<String, Object> ligne = new LinkedHashMap<>();
                    ligne.put("type", type.name());
                    ligne.put("push", trouvee == null || Boolean.TRUE.equals(trouvee.getPush()));
                    ligne.put("courriel", trouvee != null && Boolean.TRUE.equals(trouvee.getCourriel()));
                    ligne.put("son", trouvee == null ? "mutuelle-default" : trouvee.getSon());
                    return ligne;
                })
                .toList();
        return ResponseEntity.ok(toutes);
    }

    @PutMapping("/preferences")
    public ResponseEntity<Void> modifierPreference(@Valid @RequestBody PreferenceNotificationRequest request) {
        PreferenceNotification preference = preferences
                .findByTypeCompteAndCompteIdAndType(typeCompteCourant(), compteCourant(), request.getType())
                .orElseGet(() -> PreferenceNotification.builder()
                        .typeCompte(typeCompteCourant())
                        .compteId(compteCourant())
                        .type(request.getType())
                        .build());
        if (request.getPush() != null) {
            preference.setPush(request.getPush());
        }
        if (request.getCourriel() != null) {
            preference.setCourriel(request.getCourriel());
        }
        if (request.getSon() != null) {
            preference.setSon(request.getSon());
        }
        preferences.save(preference);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------------------------

    private Map<String, Object> decrire(Notification notification, Locale locale) {
        Map<String, Object> valeurs = notification.getParametres() == null
                ? Map.of() : notification.getParametres();
        Map<String, Object> ligne = new LinkedHashMap<>();
        ligne.put("id", notification.getId());
        ligne.put("type", notification.getType().name());
        ligne.put("titre", messages.text(notification.getType().titleKey(), valeurs, locale));
        ligne.put("corps", messages.text(notification.getType().bodyKey(), valeurs, locale));
        ligne.put("route", notification.getRoute());
        ligne.put("dateCreation", notification.getDateCreation());
        ligne.put("lue", notification.getDateLecture() != null);
        return ligne;
    }

    private TypeCompte typeCompteCourant() {
        return currentAccount.isBoard() ? TypeCompte.POSTE : TypeCompte.MEMBRE;
    }

    private String compteCourant() {
        return currentAccount.subject().orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
    }

    /**
     * Le membre derrière le compte connecté : lui-même, ou celui qui occupe le poste. Le
     * jeton porte déjà cet identifiant, il n'y a donc rien à chercher d'autre.
     */
    private Membre membreCourant() {
        return currentAccount.memberId().flatMap(membres::findById).orElse(null);
    }
}
