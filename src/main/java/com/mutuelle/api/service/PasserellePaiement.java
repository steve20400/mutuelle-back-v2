package com.mutuelle.api.service;

import com.mutuelle.api.entity.EtatPaiement;
import com.mutuelle.api.entity.Operateur;
import com.mutuelle.api.entity.PaiementOperateur;

/**
 * Porte unique vers un opérateur de téléphonie (tâche T16).
 *
 * <p>Une interface, et trois façons de la remplir : MTN MoMo, Orange Money, et une troisième qui
 * se contente d'écrire dans les journaux quand aucune clé n'est fournie. Ni MTN ni Orange ne
 * donnent de clés sans compte marchand, et <b>la mutuelle n'en a pas</b> : c'est une association
 * d'anciens de l'école, pas un commerce. Sans cette troisième mise en œuvre, toute la tâche
 * resterait inerte et l'application ne pourrait pas être écrite.</p>
 *
 * <p>Deux opérations seulement, parce que c'est tout ce que les deux opérateurs ont en commun :
 * <b>demander</b>, puis <b>interroger</b>. La réponse à la demande ne dit jamais que le paiement a
 * eu lieu — c'est l'interrogation qui le dit.</p>
 */
public interface PasserellePaiement {

    /** À quel opérateur cette passerelle parle. */
    Operateur operateur();

    /**
     * Demande le paiement. Le membre reçoit alors une demande de code sur son téléphone.
     *
     * @param paiement le paiement à demander, sa référence déjà fixée
     * @param adresseDeRappel adresse que l'opérateur appellera, jeton compris, ou {@code null}
     * @return ce que l'opérateur a répondu — <b>jamais un paiement abouti</b> : au mieux une
     *         demande acceptée
     */
    Reponse demander(PaiementOperateur paiement, String adresseDeRappel);

    /**
     * Demande à l'opérateur où en est ce paiement.
     *
     * <p>C'est la seule source de vérité. Un rappel reçu n'est qu'un signal disant qu'il faut
     * regarder maintenant ; la décision de créditer ne se prend que sur cette réponse.</p>
     */
    Reponse interroger(PaiementOperateur paiement);

    /**
     * Ce que l'opérateur a répondu.
     *
     * @param acceptee la demande a été reçue (pour {@link #demander}), ou l'interrogation a abouti
     * @param etat     l'état à retenir ; {@link EtatPaiement#DEMANDE} tant que rien n'est tranché
     * @param detail   la réponse telle quelle, pour comprendre après coup
     */
    record Reponse(boolean acceptee, EtatPaiement etat, String detail) {

        public static Reponse enAttente(String detail) {
            return new Reponse(true, EtatPaiement.DEMANDE, detail);
        }

        public static Reponse abouti(String detail) {
            return new Reponse(true, EtatPaiement.ABOUTI, detail);
        }

        public static Reponse echouee(String detail) {
            return new Reponse(false, EtatPaiement.ECHOUE, detail);
        }

        /**
         * L'opérateur n'a pas répondu, ou a répondu une erreur passagère.
         *
         * <p>L'état ne bouge pas : un opérateur injoignable n'est pas un paiement refusé, et le
         * supposer ferait perdre de l'argent au membre.</p>
         */
        public static Reponse injoignable(String detail) {
            return new Reponse(false, null, detail);
        }
    }
}
