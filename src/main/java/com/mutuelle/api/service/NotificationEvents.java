package com.mutuelle.api.service;

import com.mutuelle.api.entity.IntitulePoste;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.TypeNotification;
import com.mutuelle.api.repository.PosteRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Les événements de la mutuelle, traduits en notifications (tâche T8).
 *
 * <p>Une couche mince, mais qui a sa raison d'être : sans elle, chaque service devrait
 * savoir que « une demande de versement prévient le trésorier » et « une demande de sortie
 * prévient le secrétaire général ». Ces règles sont rassemblées ici, où on peut les lire
 * d'un coup d'œil et les changer en un endroit.</p>
 *
 * <p>Ces appels remplacent les lignes {@code [NOTIFICATION - TRESORIER]} qui n'allaient que
 * dans les journaux du serveur, où personne ne les lisait.</p>
 */
@Service
public class NotificationEvents {

    private final NotificationService notifications;
    private final PosteRepository postes;

    public NotificationEvents(NotificationService notifications, PosteRepository postes) {
        this.notifications = notifications;
        this.postes = postes;
    }

    /** Une demande d'argent vient d'arriver au poste qui doit la traiter. */
    public void demandeRecue(IntitulePoste destinataire, Membre demandeur, String operation, BigDecimal montant) {
        postes.findByIntitule(destinataire).ifPresent(poste ->
                notifications.notifyPoste(poste, TypeNotification.DEMANDE_RECUE, Map.of(
                        "membre", nomDe(demandeur),
                        "operation", operation,
                        "montant", montant == null ? BigDecimal.ZERO : montant)));
    }

    /** La demande du membre a été acceptée. */
    public void demandeAcceptee(Membre membre, String operation, BigDecimal montant) {
        notifications.notifyMembre(membre, TypeNotification.DEMANDE_ACCEPTEE, Map.of(
                "operation", operation,
                "montant", montant == null ? BigDecimal.ZERO : montant));
    }

    /** La demande du membre a été refusée. */
    public void demandeRefusee(Membre membre, String operation, BigDecimal montant) {
        notifications.notifyMembre(membre, TypeNotification.DEMANDE_REFUSEE, Map.of(
                "operation", operation,
                "montant", montant == null ? BigDecimal.ZERO : montant));
    }

    /** Un emprunt vient d'être accordé. */
    public void pretAccorde(Membre membre, BigDecimal montant, Object echeance) {
        notifications.notifyMembre(membre, TypeNotification.PRET_ACCORDE, Map.of(
                "montant", montant == null ? BigDecimal.ZERO : montant,
                "echeance", String.valueOf(echeance)));
    }

    /** Le compte a été fermé après plusieurs mots de passe faux (tâche T7). */
    public void compteVerrouille(Membre membre, long minutes) {
        notifications.notifyMembre(membre, TypeNotification.COMPTE_VERROUILLE, Map.of("minutes", minutes));
    }

    /** Connexion depuis un téléphone encore jamais vu sur ce compte. */
    public void nouvelAppareil(Membre membre) {
        notifications.notifyMembre(membre, TypeNotification.NOUVEL_APPAREIL, Map.of());
    }

    private static String nomDe(Membre membre) {
        if (membre == null) {
            return "";
        }
        String prenom = membre.getPrenom() == null ? "" : membre.getPrenom().trim();
        return (membre.getNom() + " " + prenom).trim();
    }
}
