package com.mutuelle.api.entity;

/**
 * Opération qui porte un moyen de paiement (tâche T19).
 *
 * <p>Versement, sortie et remboursement n'ont aucune table commune, mais tous les trois
 * répondent à la même question : <b>par où l'argent est-il passé ?</b> L'interface évite d'écrire
 * trois fois la même chose, et surtout d'en oublier une le jour où un quatrième type d'opération
 * apparaîtra.</p>
 *
 * <p>Les accesseurs sont ceux que Lombok engendre déjà à partir des champs des trois entités.</p>
 */
public interface OperationPayee {

    MoyenPaiement getMoyenPaiement();

    void setMoyenPaiement(MoyenPaiement moyenPaiement);

    String getRemisA();

    void setRemisA(String remisA);
}
