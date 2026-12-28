package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.event.DataChangeNotifier;
import com.mutuelle.api.security.CurrentAccount;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Flux d'événements qui prévient les écrans ouverts d'un changement de données (tâches T0, T12).
 *
 * <p>Le jeton est exigé comme sur toute autre route, mais il voyage ici <b>en paramètre
 * d'adresse</b> : l'interface {@code EventSource} des navigateurs ne sait pas envoyer d'en-tête,
 * et {@code SecurityConfig} fait cette exception pour ce seul flux.</p>
 *
 * <p>L'identité du jeton est retenue au moment de l'abonnement : c'est elle qui décide de ce que
 * cet écran recevra (tâche T12).</p>
 */
@RestController
@RequestMapping(Routes.EVENTS)
@CrossOrigin(origins = "*")
public class SseController {

    private final DataChangeNotifier dataChangeNotifier;
    private final CurrentAccount currentAccount;

    public SseController(DataChangeNotifier dataChangeNotifier, CurrentAccount currentAccount) {
        this.dataChangeNotifier = dataChangeNotifier;
        this.currentAccount = currentAccount;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        // Quand le jeton n'est pas exigé (SECURITY_JWT_REQUIRED=false), aucune demande n'est
        // authentifiée : l'abonné est alors traité comme le bureau, c'est-à-dire qu'il reçoit
        // tout, exactement comme avant cette tâche. C'est ce qui permet de livrer le ciblage
        // sans rien casser du mode de démonstration.
        boolean bureau = currentAccount.isBoard() || !currentAccount.isAuthenticated();
        return dataChangeNotifier.subscribe(currentAccount.memberId().orElse(null), bureau);
    }

    @Scheduled(fixedDelay = 30_000)
    public void heartbeat() {
        dataChangeNotifier.sendHeartbeat();
    }
}
