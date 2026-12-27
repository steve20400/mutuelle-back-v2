package com.mutuelle.api.event;

import com.mutuelle.api.config.Routes;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Flux temps réel : prévient les écrans ouverts qu'une donnée a changé (tâches T0 et T12).
 *
 * <p><b>Ce qui a changé à la tâche T12.</b> Le flux envoyait le même événement à <i>tous</i> les
 * abonnés : « quelque chose a bougé du côté des versements ». Deux défauts. D'abord, un membre
 * était réveillé par l'activité des soixante autres, et apprenait donc qu'il s'en passait — rien
 * de grave, mais rien de légitime non plus. Ensuite, l'application ne pouvait que tout
 * recharger, faute de savoir quoi.</p>
 *
 * <p>Chaque abonnement garde désormais <b>qui écoute</b>, et chaque événement <b>qui il
 * concerne</b> :</p>
 * <ul>
 *   <li>un changement général — exercice, paramètres — part vers tout le monde ;</li>
 *   <li>un changement qui concerne un membre part vers ce membre <i>et</i> vers le bureau, qui a
 *       le circuit de validation à suivre ;</li>
 *   <li>un changement dont on ne sait pas quel membre il concerne ne part que vers le bureau.
 *       C'est le côté prudent : mieux vaut un écran de membre qui se rafraîchit une seconde plus
 *       tard, en changeant d'onglet, qu'un membre prévenu de ce qui arrive aux autres.</li>
 * </ul>
 *
 * <p><b>L'événement ne porte aucune donnée personnelle ni aucun montant</b> : seulement de quoi
 * savoir quoi recharger. Le téléphone relit ensuite par les routes normales, avec ses propres
 * droits — ce qui garantit qu'il ne verra rien de plus que ce à quoi il a droit, même si le flux
 * se trompait de destinataire.</p>
 *
 * <p>Les abonnements vivent en mémoire. Cela suffit tant qu'une seule instance du serveur
 * tourne, ce qui est le cas de notre hébergement. Pour en faire tourner plusieurs, il faudrait
 * un relais — Redis, ou {@code LISTEN/NOTIFY} de PostgreSQL —, sans quoi un membre abonné à une
 * instance ne verrait pas ce qui se passe sur l'autre.</p>
 */
@Service
@Slf4j
public class DataChangeNotifier {

    /**
     * Un écran ouvert, et ce qu'on sait de lui. {@code membreId} est nul pour un poste du bureau
     * dont aucun membre n'est titulaire — cas théorique, mais le flux ne doit pas s'y casser.
     */
    private record Abonnement(SseEmitter emitter, String membreId, boolean bureau) {
    }

    /**
     * Marque posée sur la demande en cours quand un service a publié un événement précis. Le
     * filtre général s'efface alors : sans cela, chaque opération enverrait deux événements, un
     * précis et un approximatif.
     */
    private static final String DEJA_PUBLIE = DataChangeNotifier.class.getName() + ".publie";

    private final List<Abonnement> abonnements = new CopyOnWriteArrayList<>();

    /**
     * Ouvre un flux pour l'écran qui se connecte.
     *
     * @param membreId identifiant du membre concerné par le jeton, pour ne lui envoyer que ce
     *                 qui le regarde
     * @param bureau   vrai pour un poste du bureau, qui suit le circuit de validation
     */
    public SseEmitter subscribe(String membreId, boolean bureau) {
        SseEmitter emitter = new SseEmitter(0L);
        Abonnement abonnement = new Abonnement(emitter, membreId, bureau);
        abonnements.add(abonnement);
        emitter.onCompletion(() -> abonnements.remove(abonnement));
        emitter.onTimeout(() -> abonnements.remove(abonnement));
        emitter.onError(ex -> abonnements.remove(abonnement));

        // Un premier battement, tout de suite. Sans lui, le serveur n'écrit rien tant qu'un
        // événement ne survient pas : les en-têtes de la réponse ne partent donc pas, et le
        // client reste devant une connexion qui paraît muette — jusqu'à trente secondes, le
        // temps du battement suivant. C'est aussi ce qui permet à l'application de savoir que
        // son abonnement est bien ouvert, et de remettre à zéro son délai de reconnexion.
        try {
            emitter.send(SseEmitter.event().name("ping").data("ok"));
        } catch (IOException | IllegalStateException e) {
            abonnements.remove(abonnement);
            emitter.completeWithError(e);
            return emitter;
        }

        log.debug("[TEMPS REEL] Nouvel abonnement (membre {}, bureau {}) : {} au total",
                membreId, bureau, abonnements.size());
        return emitter;
    }

    /** Nombre d'écrans actuellement à l'écoute, pour les journaux et les vérifications. */
    public int abonnes() {
        return abonnements.size();
    }

    /**
     * Publie un événement précis, depuis le service qui sait de qui et de quoi il s'agit.
     *
     * @param membreId le membre concerné, ou {@code null} pour un changement général
     * @param entiteId l'opération concernée, pour que l'application puisse recharger juste elle
     */
    public void publish(DataChangeType type, String membreId, String entiteId) {
        marquerLaDemande();
        envoyer(type, type.scope(), membreId, entiteId);
    }

    /**
     * Envoi approximatif à partir de la seule adresse appelée, pour les routes qu'aucun service
     * ne couvre encore. Les changements qui concernent un membre précis ne partent alors que
     * vers le bureau, faute de savoir lequel.
     */
    public void notifyChanges(List<DataChangeScope> scopes, String path) {
        if (scopes == null || scopes.isEmpty()) {
            return;
        }
        for (DataChangeScope scope : scopes) {
            if (scope != null) {
                envoyer(DataChangeType.DATA_CHANGED, scope, null, null);
            }
        }
    }

    /** Vrai si un service a déjà publié un événement précis pour la demande en cours. */
    public boolean dejaPublie() {
        Object marque = RequestContextHolder.getRequestAttributes() == null ? null
                : RequestContextHolder.getRequestAttributes().getAttribute(DEJA_PUBLIE, 0);
        return Boolean.TRUE.equals(marque);
    }

    private static void marquerLaDemande() {
        if (RequestContextHolder.getRequestAttributes() != null) {
            RequestContextHolder.getRequestAttributes().setAttribute(DEJA_PUBLIE, Boolean.TRUE, 0);
        }
    }

    private void envoyer(DataChangeType type, DataChangeScope scope, String membreId, String entiteId) {
        String json = json(type, scope, membreId, entiteId);
        List<Abonnement> morts = new ArrayList<>();
        for (Abonnement abonnement : abonnements) {
            if (!concerne(abonnement, scope, membreId)) {
                continue;
            }
            try {
                abonnement.emitter().send(SseEmitter.event().name("refresh").data(json));
            } catch (IOException | IllegalStateException e) {
                // Écran fermé entre-temps, ou réseau coupé : on retire l'abonnement sans bruit.
                morts.add(abonnement);
            }
        }
        abonnements.removeAll(morts);
    }

    /** À qui cet événement doit parvenir. Voir la description de la classe pour les trois cas. */
    private static boolean concerne(Abonnement abonnement, DataChangeScope scope, String membreId) {
        if (scope == DataChangeScope.exercices || scope == DataChangeScope.parametres) {
            return true;
        }
        if (abonnement.bureau()) {
            return true;
        }
        return membreId != null && membreId.equals(abonnement.membreId());
    }

    /**
     * L'événement, écrit à la main. Quatre champs plats, aucun texte libre : il n'y a rien à
     * échapper au-delà des guillemets, et cela évite de dépendre d'une bibliothèque de
     * sérialisation dont la version a déjà changé sous nos pieds une fois (voir la fiche T0).
     */
    private static String json(DataChangeType type, DataChangeScope scope, String membreId, String entiteId) {
        StringBuilder json = new StringBuilder(96);
        json.append("{\"type\":\"").append(type.name())
                .append("\",\"scope\":\"").append(scope.name()).append('"');
        if (membreId != null) {
            json.append(",\"memberId\":\"").append(echapper(membreId)).append('"');
        }
        if (entiteId != null) {
            json.append(",\"entityId\":\"").append(echapper(entiteId)).append('"');
        }
        return json.append('}').toString();
    }

    /** Les identifiants sont des UUID, mais on ne parie pas là-dessus pour composer du JSON. */
    private static String echapper(String valeur) {
        return valeur.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public void sendHeartbeat() {
        List<Abonnement> morts = new ArrayList<>();
        for (Abonnement abonnement : abonnements) {
            try {
                abonnement.emitter().send(SseEmitter.event().name("ping").data("ok"));
            } catch (IOException | IllegalStateException e) {
                morts.add(abonnement);
            }
        }
        abonnements.removeAll(morts);
    }

    /**
     * Plusieurs familles de données peuvent bouger à la fois : un versement validé change aussi
     * le membre (dettes, statut de paiement).
     */
    public List<DataChangeScope> resolveScopes(String path) {
        Set<DataChangeScope> scopes = new LinkedHashSet<>();
        if (path == null) {
            scopes.add(DataChangeScope.all);
            return new ArrayList<>(scopes);
        }
        if (path.startsWith(Routes.MEMBERS)) {
            scopes.add(DataChangeScope.membres);
        } else if (path.startsWith(Routes.PAYMENTS)) {
            scopes.add(DataChangeScope.versements);
            scopes.add(DataChangeScope.membres);
        } else if (path.startsWith(Routes.DISBURSEMENTS) || path.contains("/sorties")) {
            scopes.add(DataChangeScope.sorties);
            scopes.add(DataChangeScope.membres);
            scopes.add(DataChangeScope.prets);
        } else if (path.startsWith(Routes.REPAYMENTS)) {
            scopes.add(DataChangeScope.remboursements);
            scopes.add(DataChangeScope.membres);
            scopes.add(DataChangeScope.prets);
        } else if (path.startsWith(Routes.LOANS)) {
            scopes.add(DataChangeScope.prets);
            scopes.add(DataChangeScope.membres);
        } else if (path.startsWith(Routes.FISCAL_YEARS)) {
            scopes.add(DataChangeScope.exercices);
            scopes.add(DataChangeScope.membres);
        } else if (path.startsWith(Routes.SETTINGS)
                || path.startsWith(Routes.AID_SETTINGS)
                || path.startsWith(Routes.POSITIONS)) {
            scopes.add(DataChangeScope.parametres);
        } else {
            scopes.add(DataChangeScope.all);
        }
        return new ArrayList<>(scopes);
    }
}
