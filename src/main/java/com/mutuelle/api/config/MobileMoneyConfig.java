package com.mutuelle.api.config;

import com.mutuelle.api.entity.Operateur;
import com.mutuelle.api.service.MtnMomoPasserelle;
import com.mutuelle.api.service.OrangeMoneyPasserelle;
import com.mutuelle.api.service.PasserelleJournalisee;
import com.mutuelle.api.service.PasserellePaiement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Choisit, pour chaque opérateur, la passerelle à employer (tâche T16).
 *
 * <p>Avec des clés : l'interface de l'opérateur. Sans : une passerelle qui journalise la demande et
 * n'appelle personne. Le reste de l'application ne connaît que {@link PasserellePaiement}, donc le
 * parcours complet se déroule à l'identique dans les deux cas — c'est le même choix qu'aux tâches
 * T9 (courriels) et T14 (assistant), et pour la même raison : <b>rien ne doit casser faute de
 * clé</b>.</p>
 */
@Configuration
public class MobileMoneyConfig {

    private static final Logger log = LoggerFactory.getLogger(MobileMoneyConfig.class);

    @Bean
    public List<PasserellePaiement> passerellesDePaiement(MobileMoneyProperties properties) {
        PasserellePaiement mtn;
        if (properties.mtn() != null && properties.mtn().configured()) {
            log.info("[PAIEMENT] MTN MoMo configure, environnement {}", properties.mtn().environnement());
            mtn = new MtnMomoPasserelle(properties.mtn(), properties.timeout());
        } else {
            log.warn("[PAIEMENT] Aucune cle MTN MoMo : les demandes seront seulement journalisees "
                    + "et le tresorier validera a la main, comme aujourd'hui.");
            mtn = new PasserelleJournalisee(Operateur.MTN_MOMO);
        }

        PasserellePaiement orange;
        if (properties.orange() != null && properties.orange().configured()) {
            log.info("[PAIEMENT] Orange Money configure");
            orange = new OrangeMoneyPasserelle(properties.orange(), properties.timeout());
        } else {
            log.warn("[PAIEMENT] Aucune cle Orange Money : les demandes seront seulement journalisees.");
            orange = new PasserelleJournalisee(Operateur.ORANGE_MONEY);
        }

        return List.of(mtn, orange);
    }
}
