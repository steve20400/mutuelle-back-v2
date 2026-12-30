package com.mutuelle.api.entity;

/**
 * Où en est un paiement conduit par un opérateur (tâche T16).
 *
 * <p><b>Quatre états et non deux</b>, parce que « pas abouti » recouvre trois situations
 * différentes : le membre n'a pas encore tapé son code, il a refusé, ou il n'a jamais répondu.
 * Les confondre reviendrait soit à abandonner un paiement en cours, soit à attendre
 * indéfiniment un paiement refusé.</p>
 */
public enum EtatPaiement {

    /**
     * Demande envoyée, réponse attendue.
     *
     * <p>C'est l'état d'un paiement dont l'opérateur a répondu « 202 Accepted » : la demande est
     * reçue, <b>rien n'est payé</b>. Confondre les deux est l'erreur qui coûte le plus cher.</p>
     */
    DEMANDE,

    /** L'opérateur confirme le paiement. C'est le seul état qui autorise à créditer. */
    ABOUTI,

    /** Refusé : code faux, solde insuffisant, ou le membre a refusé. Il peut recommencer. */
    ECHOUE,

    /**
     * Aucune réponse au terme du délai.
     *
     * <p>Distinct d'un échec : l'argent n'a peut-être jamais quitté le compte du membre, mais
     * nous n'en savons rien. Un paiement expiré est repris, jamais recrédité d'office.</p>
     */
    EXPIRE;

    /** Un paiement attend encore sa réponse : c'est lui que la reprise réinterroge. */
    public boolean enAttente() {
        return this == DEMANDE;
    }
}
