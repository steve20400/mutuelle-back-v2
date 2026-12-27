package com.mutuelle.api.service;

import com.mutuelle.api.entity.Exercice;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.Pret;
import com.mutuelle.api.entity.RappelEnvoye;
import com.mutuelle.api.entity.TypeNotification;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PretRepository;
import com.mutuelle.api.repository.RappelEnvoyeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Rappels automatiques des échéances (tâche T8).
 *
 * <p>Tous les matins à 8 h, heure du Cameroun. Un rappel part <b>sept jours, trois jours et
 * un jour avant l'échéance, puis le jour même</b> — quatre occasions, pas davantage : la
 * table {@code rappels_envoyes} garde la trace de ce qui est déjà parti, sans quoi la tâche
 * enverrait le même message chaque matin.</p>
 *
 * <p>Deux échéances sont suivies : celle des emprunts non remboursés, et la date limite de
 * la solidarité, que le secrétaire général fixe à l'ouverture de l'exercice. Tant qu'il ne
 * l'a pas fixée, les rappels de solidarité ne partent pas : on ne saurait pas de quand
 * compter.</p>
 */
@Service
@Transactional
public class ReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);

    /** Jours avant l'échéance où un rappel part. 0 signifie le jour même. */
    private static final List<Integer> JOURS_AVANT = List.of(7, 3, 1, 0);

    private final PretRepository prets;
    private final MembreRepository membres;
    private final RappelEnvoyeRepository rappels;
    private final ExerciceService exercices;
    private final NotificationService notifications;

    public ReminderScheduler(PretRepository prets, MembreRepository membres, RappelEnvoyeRepository rappels,
                             ExerciceService exercices, NotificationService notifications) {
        this.prets = prets;
        this.membres = membres;
        this.rappels = rappels;
        this.exercices = exercices;
        this.notifications = notifications;
    }

    /**
     * 8 h du matin, heure du Cameroun. L'heure du serveur ne convient pas : l'hébergeur est
     * en Europe, et un rappel arrivant à 6 h du matin réveillerait les membres.
     */
    @Scheduled(cron = "0 0 8 * * *", zone = "Africa/Douala")
    public void envoyerLesRappels() {
        LocalDate aujourdhui = LocalDate.now(java.time.ZoneId.of("Africa/Douala"));
        int partis = rappelsDesPrets(aujourdhui) + rappelsDeSolidarite(aujourdhui);
        if (partis > 0) {
            log.info("[RAPPELS] {} rappel(s) envoye(s)", partis);
        }
    }

    private int rappelsDesPrets(LocalDate aujourdhui) {
        int partis = 0;
        for (Integer avant : JOURS_AVANT) {
            LocalDate echeance = aujourdhui.plusDays(avant);
            List<Pret> dus = prets.findByStatutAndDateEcheanceBetween(
                    "non rembourse", echeance.atStartOfDay(), echeance.atTime(23, 59, 59));
            for (Pret pret : dus) {
                if (dejaEnvoye(TypeNotification.ECHEANCE_PRET, pret.getId(), avant)) {
                    continue;
                }
                notifications.notifyMembre(pret.getMembre(), TypeNotification.ECHEANCE_PRET, Map.of(
                        "montant", montant(pret.getMontant()),
                        "echeance", echeance.toString(),
                        "jours", avant));
                marquerEnvoye(TypeNotification.ECHEANCE_PRET, pret.getId(), avant);
                partis++;
            }
        }
        return partis;
    }

    private int rappelsDeSolidarite(LocalDate aujourdhui) {
        Exercice exercice = exercices.getExerciceEnCours().orElse(null);
        if (exercice == null || exercice.getDateLimiteSolidarite() == null) {
            return 0;
        }
        LocalDate limite = exercice.getDateLimiteSolidarite();
        Integer avant = JOURS_AVANT.stream()
                .filter(jours -> aujourdhui.plusDays(jours).equals(limite))
                .findFirst()
                .orElse(null);
        if (avant == null) {
            return 0;
        }
        int partis = 0;
        for (Membre membre : membres.findAll()) {
            BigDecimal reste = membre.getDetteSolidarite();
            if (reste == null || reste.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            // La cible est le membre : deux membres differents recoivent bien chacun le leur.
            if (dejaEnvoye(TypeNotification.ECHEANCE_SOLIDARITE, membre.getId(), avant)) {
                continue;
            }
            notifications.notifyMembre(membre, TypeNotification.ECHEANCE_SOLIDARITE, Map.of(
                    "montant", montant(reste),
                    "echeance", limite.toString(),
                    "jours", avant));
            marquerEnvoye(TypeNotification.ECHEANCE_SOLIDARITE, membre.getId(), avant);
            partis++;
        }
        return partis;
    }

    private boolean dejaEnvoye(TypeNotification type, String cibleId, Integer avant) {
        return rappels.existsByTypeAndCibleIdAndDecalageJours(type, cibleId, avant);
    }

    private void marquerEnvoye(TypeNotification type, String cibleId, Integer avant) {
        rappels.save(RappelEnvoye.builder().type(type).cibleId(cibleId).decalageJours(avant).build());
    }

    private static Object montant(BigDecimal valeur) {
        return valeur == null ? BigDecimal.ZERO : valeur;
    }

    /** Passage manuel, pour la démonstration et les vérifications automatiques. */
    public int declencherMaintenant() {
        LocalDate aujourdhui = LocalDate.now(java.time.ZoneId.of("Africa/Douala"));
        return rappelsDesPrets(aujourdhui) + rappelsDeSolidarite(aujourdhui);
    }
}
