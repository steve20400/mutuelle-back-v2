package com.mutuelle.api.service;

import com.mutuelle.api.entity.IntitulePoste;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.TypeNotification;
import com.mutuelle.api.repository.PosteRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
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

    /**
     * La demande du membre a été refusée, avec son motif (tâche T15).
     *
     * <p>Le motif voyage jusque dans la notification : c'est souvent le seul endroit où le membre
     * la lira, et « demande refusée » tout court l'oblige à aller demander pourquoi.</p>
     */
    public void demandeRefusee(Membre membre, String operation, BigDecimal montant, String motif) {
        notifications.notifyMembre(membre, TypeNotification.DEMANDE_REFUSEE, Map.of(
                "operation", operation,
                "montant", montant == null ? BigDecimal.ZERO : montant,
                "motif", motif == null || motif.isBlank() ? "" : motif));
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

    /**
     * Un membre vient de déclarer qu'il n'est pas à l'origine d'une opération (tâche T11).
     *
     * <p>Le trésorier et le président sont prévenus dans les deux cas : ce sont eux qui
     * traitent l'incident. Le président l'est aussi, et non le seul trésorier, parce qu'une
     * opération contestée met en cause la façon dont l'argent est sorti — y compris, le cas
     * échéant, par le trésorier lui-même.</p>
     *
     * @param bloque vrai quand l'opération était déjà exécutée : le compte est fermé en
     *               attendant, et le membre en est averti
     */
    public void operationContestee(Membre membre, BigDecimal montant, boolean bloque) {
        Map<String, Object> valeurs = Map.of(
                "membre", nomDe(membre),
                "montant", montant == null ? BigDecimal.ZERO : montant);
        for (IntitulePoste destinataire : List.of(IntitulePoste.TRESORIER, IntitulePoste.PRESIDENT)) {
            postes.findByIntitule(destinataire).ifPresent(poste ->
                    notifications.notifyPoste(poste, TypeNotification.OPERATION_CONTESTEE, valeurs));
        }
        if (bloque) {
            notifications.notifyMembre(membre, TypeNotification.COMPTE_BLOQUE,
                    Map.of("montant", montant == null ? BigDecimal.ZERO : montant));
        }
    }

    /**
     * Une personne invitée a rempli sa fiche d'inscription (tâche T18) : le secrétaire général
     * doit se prononcer. Lui seul est prévenu — c'est lui qui valide.
     */
    public void inscriptionAValider(String nomDeLInvite) {
        postes.findByIntitule(IntitulePoste.SECRETAIRE_GENERAL).ifPresent(poste ->
                notifications.notifyPoste(poste, TypeNotification.INSCRIPTION_A_VALIDER,
                        Map.of("personne", nomDeLInvite == null ? "" : nomDeLInvite)));
    }

    private static String nomDe(Membre membre) {
        if (membre == null) {
            return "";
        }
        String prenom = membre.getPrenom() == null ? "" : membre.getPrenom().trim();
        return (membre.getNom() + " " + prenom).trim();
    }
}
