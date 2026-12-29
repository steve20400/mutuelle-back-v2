package com.mutuelle.api.entity;

import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;

/**
 * Ce que la personne a choisi pour payer, ou être payée (tâche T19).
 *
 * <p>Deux informations qui vont ensemble, et qui ne sont cohérentes que par paires : en Mobile
 * Money, l'argent ne passe par les mains de personne, et désigner un destinataire n'aurait aucun
 * sens ; en espèces, au contraire, <b>il faut savoir à qui</b> — c'est précisément ce que personne
 * ne pouvait dire jusqu'ici quand une somme manquait.</p>
 *
 * <p>La vérification est dans le constructeur : il n'existe donc pas d'instance incohérente, et
 * aucun service n'a à y penser.</p>
 *
 * @param moyen  Mobile Money ou espèces ; {@code null} quand l'application ne l'a pas encore
 *               renseigné — les opérations antérieures à cette tâche sont dans ce cas, et on
 *               n'invente pas un choix que personne n'a fait
 * @param remisA à qui les espèces sont remises : trésorier, secrétaire général, ou autre
 *               responsable désigné
 */
public record ChoixDePaiement(MoyenPaiement moyen, String remisA) {

    /** Ce que le serveur enregistre quand l'application ne dit rien. */
    public static final ChoixDePaiement NON_PRECISE = new ChoixDePaiement(null, null);

    public ChoixDePaiement {
        String destinataire = remisA == null || remisA.isBlank() ? null : remisA.trim();
        if (moyen == MoyenPaiement.MOBILE_MONEY && destinataire != null) {
            throw new BusinessException(ErrorCode.PAYMENT_METHOD_INCONSISTENT);
        }
        if (moyen == MoyenPaiement.ESPECES && destinataire == null) {
            throw new BusinessException(ErrorCode.CASH_RECIPIENT_REQUIRED);
        }
        remisA = destinataire;
    }

    /** Inscrit le choix sur l'opération. */
    public void appliquerA(OperationPayee operation) {
        operation.setMoyenPaiement(moyen);
        operation.setRemisA(remisA);
    }
}
