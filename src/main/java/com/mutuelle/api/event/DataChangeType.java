package com.mutuelle.api.event;

/**
 * Ce qui vient de changer, dit précisément (tâche T12).
 *
 * <p>Le flux temps réel n'envoyait jusqu'ici qu'un {@code scope} — « quelque chose a bougé du
 * côté des versements » — ce qui obligeait l'application à tout recharger. Le type permet au
 * téléphone de ne rafraîchir que ce qu'il faut, et à l'écran affiché de se mettre à jour sans
 * clignoter.</p>
 *
 * <p><b>Aucune donnée personnelle, aucun montant ne voyage dans l'événement</b> : seulement de
 * quoi savoir quoi recharger. Le téléphone relit ensuite par les routes normales, avec ses
 * propres droits — c'est ce qui garantit qu'il ne verra rien de plus que ce à quoi il a droit,
 * même si le flux se trompait de destinataire.</p>
 *
 * <p>Le nom ne change jamais une fois publié : l'application s'en sert pour choisir ce qu'elle
 * recharge, et une version déjà installée continue de l'attendre.</p>
 */
public enum DataChangeType {

    /** Un membre a demandé un versement (inscription, solidarité, épargne). */
    PAYMENT_REQUESTED(DataChangeScope.versements),
    /** Le trésorier a validé un versement : le solde du membre a changé. */
    PAYMENT_VALIDATED(DataChangeScope.versements),
    /** Le trésorier a refusé un versement. */
    PAYMENT_REFUSED(DataChangeScope.versements),

    /** Un membre a demandé un retrait, un emprunt ou une aide. */
    DISBURSEMENT_REQUESTED(DataChangeScope.sorties),
    /** Une sortie a avancé dans le circuit de validation. */
    DISBURSEMENT_VALIDATED(DataChangeScope.sorties),
    /** Une sortie a été refusée. */
    DISBURSEMENT_REFUSED(DataChangeScope.sorties),

    /** Un membre a demandé un remboursement d'emprunt. */
    REPAYMENT_REQUESTED(DataChangeScope.remboursements),
    /** Un remboursement a été validé : l'emprunt a changé. */
    REPAYMENT_VALIDATED(DataChangeScope.remboursements),
    /** Un remboursement a été refusé. */
    REPAYMENT_REFUSED(DataChangeScope.remboursements),

    /** Changement qui ne concerne personne en particulier : exercice, paramètres. */
    DATA_CHANGED(DataChangeScope.all);

    private final DataChangeScope scope;

    DataChangeType(DataChangeScope scope) {
        this.scope = scope;
    }

    /** Famille de données concernée, que l'application utilise pour cibler son rafraîchissement. */
    public DataChangeScope scope() {
        return scope;
    }
}
