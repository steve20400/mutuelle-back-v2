package com.mutuelle.api.service;

import java.util.List;
import java.util.Optional;

/**
 * Le fournisseur du modèle de langage, vu par l'application (tâche T14).
 *
 * <p>Une interface, pour que changer de fournisseur n'oblige pas à toucher au reste : le choix
 * se fait par le réglage {@code ASSISTANT_PROVIDER}. C'est le même procédé que pour l'envoi des
 * courriels (tâche T9), où l'absence de clé fait basculer sur une implémentation inerte sans
 * rien casser.</p>
 */
public interface AssistantClient {

    /** Un tour de la conversation. {@code role} vaut {@code user} ou {@code model}. */
    record Tour(String role, String texte) {
    }

    /**
     * Ce que l'assistant répond : une réponse rédigée, et éventuellement l'écran à ouvrir.
     *
     * @param ecran clé d'un écran de l'application, ou {@code null}. Toujours vérifiée contre
     *              la liste fermée des écrans avant d'être renvoyée : l'assistant ne doit pas
     *              pouvoir désigner un écran qui n'existe pas.
     */
    record Reponse(String texte, String ecran) {
    }

    /**
     * @param consignes      les consignes fixes et le fichier de connaissances
     * @param conversation   les derniers tours, le plus ancien d'abord
     * @param ecransPossibles la liste fermée des écrans que la réponse peut désigner
     * @return la réponse, ou vide si le fournisseur n'a pas répondu — l'appelant sert alors son
     *         message de repli
     */
    Optional<Reponse> repondre(String consignes, List<Tour> conversation, List<String> ecransPossibles);
}
