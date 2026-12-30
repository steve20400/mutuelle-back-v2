package com.mutuelle.api.service;

import com.mutuelle.api.entity.Operateur;
import com.mutuelle.api.entity.PaiementOperateur;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Passerelle de repli : écrit la demande dans les journaux et n'appelle personne (tâche T16).
 *
 * <p>Elle existe pour la même raison que l'envoi de courriels par les journaux (tâche T9) et que
 * le message de repli de l'assistant (tâche T14) : <b>la mutuelle n'a pas de compte marchand</b>,
 * donc pas de clés. Sans cette passerelle, l'application mobile ne pourrait être ni écrite ni
 * essayée avant l'ouverture d'un compte chez un opérateur.</p>
 *
 * <p>Elle ne fait <b>jamais</b> aboutir un paiement — même pour faire plaisir aux essais. Un
 * paiement qui aboutit tout seul crédite une caisse qui n'a rien reçu, et c'est exactement
 * l'erreur que toute cette tâche cherche à empêcher. Le paiement reste donc « demandé », et
 * l'opération suit le chemin d'aujourd'hui : le trésorier valide à la main.</p>
 */
public class PasserelleJournalisee implements PasserellePaiement {

    private static final Logger log = LoggerFactory.getLogger(PasserelleJournalisee.class);

    private final Operateur operateur;

    public PasserelleJournalisee(Operateur operateur) {
        this.operateur = operateur;
    }

    @Override
    public Operateur operateur() {
        return operateur;
    }

    @Override
    public Reponse demander(PaiementOperateur paiement, String adresseDeRappel) {
        log.info("[PAIEMENT - SANS CLE] Demande a {} de {} FCFA sur {} pour l'operation {} {} "
                        + "(reference {}). Aucune cle d'operateur : rien n'est envoye, le tresorier "
                        + "validera a la main.",
                operateur.nom(), paiement.getMontant(), paiement.getNumero(),
                paiement.getTypeOperation(), paiement.getOperationId(), paiement.getReference());
        return Reponse.enAttente("aucune cle d'operateur : demande seulement journalisee");
    }

    @Override
    public Reponse interroger(PaiementOperateur paiement) {
        // Volontairement : l'etat ne bouge pas. Faire aboutir un paiement ici reviendrait a
        // crediter une caisse qui n'a rien recu.
        return Reponse.injoignable("aucune cle d'operateur : etat inchange");
    }
}
