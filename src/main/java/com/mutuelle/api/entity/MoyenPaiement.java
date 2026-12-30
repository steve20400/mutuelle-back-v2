package com.mutuelle.api.entity;

/**
 * Comment l'argent passe, pour une opération donnée (tâche T19).
 *
 * <p><b>L'arrivée du Mobile Money ne remplace pas le paiement direct.</b> Tout le monde n'a pas de
 * compte chez un opérateur, les frais ne conviennent pas à toutes les sommes, et le réseau n'est
 * pas toujours là. Pour chaque opération, la personne choisit — et ce choix est enregistré.</p>
 *
 * <p>Pourquoi cela compte au-delà du confort : le trésorier valide un versement « quand il a reçu
 * la somme », sans que rien ne dise <i>comment</i> elle est arrivée ni <i>à qui</i>. Le jour où une
 * somme manque, personne ne peut dire si elle devait passer par l'opérateur ou par les mains de
 * quelqu'un. Le journal (tâche T13) dit qui a validé ; il ne disait pas par où l'argent est passé.</p>
 */
public enum MoyenPaiement {

    /**
     * Par un opérateur de téléphonie (MTN MoMo, Orange Money).
     *
     * <p><b>Choisir cette valeur n'est pas payer</b> : c'est annoncer comment on compte payer. Le
     * paiement réellement conduit par l'opérateur est la tâche T16, qui n'est pas faite. D'ici là,
     * le trésorier valide comme pour les espèces, après avoir constaté l'arrivée de la somme.</p>
     */
    MOBILE_MONEY,

    /** De la main à la main, à un responsable désigné — lequel est dans {@code remisA}. */
    ESPECES
}
