package com.mutuelle.api.dto;

import com.mutuelle.api.entity.ParametresGeneraux;

import java.math.BigDecimal;

/**
 * Bornes des montants, telles que l'application doit les afficher (tâche T6).
 *
 * <p>Le mobile les lit sur {@code GET /api/parametres/limites} pour écrire « Entre 500 et
 * 5 000 000 FCFA » sous le champ et griser le bouton avant même d'envoyer quoi que ce soit.
 * Les faire venir du serveur évite qu'un chiffre changé en assemblée soit juste côté serveur
 * et faux à l'écran.</p>
 *
 * <p>Les opérations sans maximum fixe — remboursement, solidarité — sont plafonnées par ce
 * que la personne doit réellement, que le serveur seul connaît.</p>
 */
public record LimitesMontants(
        BigDecimal minEpargne, BigDecimal maxEpargne,
        BigDecimal minEmprunt, BigDecimal maxEmprunt,
        BigDecimal minRetrait, BigDecimal maxRetrait,
        BigDecimal minRemboursement,
        BigDecimal minSolidarite) {

    public static LimitesMontants de(ParametresGeneraux parametres) {
        return new LimitesMontants(
                parametres.getMontantMinEpargne(), parametres.getMontantMaxEpargne(),
                parametres.getMontantMinEmprunt(), parametres.getMontantMaxEmprunt(),
                parametres.getMontantMinRetrait(), parametres.getMontantMaxRetrait(),
                parametres.getMontantMinRemboursement(),
                parametres.getMontantMinSolidarite());
    }
}
