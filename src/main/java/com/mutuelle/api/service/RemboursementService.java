package com.mutuelle.api.service;

import com.mutuelle.api.entity.ChoixDePaiement;
import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.Exercice;
import com.mutuelle.api.entity.TypeOperation;
import com.mutuelle.api.event.DataChangeNotifier;
import com.mutuelle.api.event.DataChangeType;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.security.CurrentAccount;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.entity.Pret;
import com.mutuelle.api.entity.Remboursement;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import com.mutuelle.api.repository.PretRepository;
import com.mutuelle.api.repository.RemboursementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.mutuelle.api.security.TransactionSecurity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class RemboursementService {

    private static final Logger log = LoggerFactory.getLogger(RemboursementService.class);

    @Autowired
    private RemboursementRepository remboursementRepository;

    @Autowired
    private OperationReceiptService recus;

    @Autowired
    private DataChangeNotifier notifier;

    @Autowired
    private AuditService journal;

    @Autowired
    private TransactionSecurity transactionSecurity;

    @Autowired
    private PretRepository pretRepository;

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private ParametresGenerauxRepository parametresGenerauxRepository;

    @Autowired
    private ParametresGenerauxService parametresGenerauxService;

    @Autowired
    private SimulationClock simulationClock;

    @Autowired
    private ExerciceService exerciceService;

    @Autowired
    private CurrentAccount currentAccount;

    @Autowired
    private Messages messages;

    public List<Pret> obtenirTousPrets() {
        return pretRepository.findAllByOrderByDatePretDesc();
    }

    public List<Remboursement> obtenirRemboursementsDuPret(String pretId) {
        return remboursementRepository.findByPretId(pretId);
    }

    public List<Remboursement> obtenirTousRemboursements() {
        return remboursementRepository.findAll();
    }

    public Remboursement demanderRemboursement(String pretId, BigDecimal montant, ChoixDePaiement choix) {
        // Au-dessus du seuil réglé en assemblée, l'opération devient sensible et réclame
        // en plus le code reçu par courriel (tâche T11) : c'est la somme qui fait le dégât,
        // pas le nom de l'opération.
        transactionSecurity.requireSensitiveIfAbove(montant);
        Exercice exercice = exerciceService.requireExerciceEnCours();
        Pret pret = pretRepository.findById(pretId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOAN_NOT_FOUND));

        if (!"non rembourse".equals(pret.getStatut())) {
            throw new BusinessException(ErrorCode.LOAN_ALREADY_REPAID);
        }

        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.AMOUNT_TOO_LOW, "min", BigDecimal.ZERO);
        }
        // Le maximum est le reste a rembourser, verifie plus bas : seul le minimum est regle.
        AmountLimits.requireWholeFrancs(montant);
        AmountLimits.requireAtLeast(montant, parametresGenerauxService.getParametres().getMontantMinRemboursement());

        Membre membre = pret.getMembre();
        // Un remboursement se déclare pour son propre emprunt : l'identifiant voyage dans le
        // corps de la demande, donc le contrôle par rôle de SecurityConfig ne suffit pas.
        currentAccount.requireSelfOrBoard(membre != null ? membre.getId() : null);
        BigDecimal detteMembre = membre.getDette() != null ? membre.getDette() : BigDecimal.ZERO;
        BigDecimal dejaEnAttente = remboursementRepository.sumMontantByPretIdAndStatut(pretId, "en_attente_tr");
        if (dejaEnAttente == null) {
            dejaEnAttente = BigDecimal.ZERO;
        }
        BigDecimal restePayable = detteMembre.subtract(dejaEnAttente);
        if (restePayable.compareTo(BigDecimal.ZERO) < 0) {
            restePayable = BigDecimal.ZERO;
        }

        if (montant.compareTo(restePayable) > 0) {
            throw new BusinessException(ErrorCode.AMOUNT_TOO_HIGH, "max", restePayable);
        }

        Remboursement remboursement = Remboursement.builder()
                .id(UUID.randomUUID().toString())
                .pret(pret)
                .exercice(exercice)
                .montant(montant)
                .dateRemboursement(simulationClock.now())
                .statut("en_attente_tr")
                .build();
        // Le moyen de paiement choisi, enregistre avec l'operation (tache T19) : le jour ou
        // une somme manque, il faut pouvoir dire par ou l'argent devait passer.
        choix.appliquerA(remboursement);


        Remboursement saved = remboursementRepository.save(remboursement);

        log.info("[NOTIFICATION - TRESORIER] Demande de remboursement créée pour l'emprunt {} (Membre: {}). Montant: {}",
                pretId, pret.getMembre().getCouriel(), montant);
        // Reçu au membre, avec le lien « Ce n'est pas moi » (tâche T11).
        recus.emettre(pret.getMembre(), TypeOperation.REMBOURSEMENT, saved.getId(), montant, "remboursement");
        // Evenement precis pour les ecrans ouverts (tache T12).
        notifier.publish(DataChangeType.REPAYMENT_REQUESTED,
                pret.getMembre() == null ? null : pret.getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.REMBOURSEMENT_DEMANDE, "remboursement", saved.getId(),
                pret.getMembre() == null ? null : pret.getMembre().getId(), montant);

        return saved;
    }

    public List<Remboursement> obtenirRemboursementsEnAttente() {
        return remboursementRepository.findByStatut("en_attente_tr");
    }

    public Remboursement validerRemboursement(String remboursementId) {
        exerciceService.requireExerciceEnCours();
        Remboursement remboursement = remboursementRepository.findById(remboursementId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPAYMENT_NOT_FOUND));

        if (!"en_attente_tr".equals(remboursement.getStatut())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", remboursement.getStatut());
        }

        remboursement.setStatut("valide_tr");
        Remboursement saved = remboursementRepository.save(remboursement);

        Pret pret = remboursement.getPret();
        Membre membre = pret.getMembre();

        // 1. Mettre à jour la dette du membre (dette d'emprunt)
        BigDecimal detteActuelle = membre.getDette() != null ? membre.getDette() : BigDecimal.ZERO;
        BigDecimal nouvelleDette = detteActuelle.subtract(remboursement.getMontant());
        if (nouvelleDette.compareTo(BigDecimal.ZERO) < 0) {
            nouvelleDette = BigDecimal.ZERO;
        }
        membre.setDette(nouvelleDette);
        membreRepository.save(membre);

        // 2. Mettre à jour la caisse des épargnes globale
        ParametresGeneraux parametres = parametresGenerauxService.getParametres();
        BigDecimal caisseEpargnes = parametres.getCaisseEpargnes() != null ? parametres.getCaisseEpargnes() : BigDecimal.ZERO;
        parametres.setCaisseEpargnes(caisseEpargnes.add(remboursement.getMontant()));
        parametresGenerauxRepository.save(parametres);

        // 3. Mettre à jour le statut du prêt et la date de remboursement
        pret.setDateRemboursement(remboursement.getDateRemboursement());
        if (nouvelleDette.compareTo(BigDecimal.ZERO) == 0) {
            pret.setStatut("rembourse");
            log.info("[EMPRUNT - SOLDE] L'emprunt {} du membre {} a été entièrement remboursé.",
                    pret.getId(), membre.getCouriel());
        } else {
            pret.setStatut("non rembourse");
        }
        pretRepository.save(pret);

        log.info("[NOTIFICATION - TRESORIER] Remboursement de {} validé pour le membre {}. Dette emprunt restante: {}. Caisse épargne mise à jour.",
                remboursement.getMontant(), membre.getCouriel(), membre.getDette());

        // Evenement precis pour les ecrans ouverts (tache T12) : le membre concerne est
        // celui de l'emprunt, et non le tresorier qui valide.
        notifier.publish(DataChangeType.REPAYMENT_VALIDATED,
                remboursement.getPret() == null || remboursement.getPret().getMembre() == null
                        ? null : remboursement.getPret().getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.REMBOURSEMENT_VALIDE, "remboursement", saved.getId(),
                remboursement.getPret() == null || remboursement.getPret().getMembre() == null
                        ? null : remboursement.getPret().getMembre().getId(), remboursement.getMontant());
        return saved;
    }

    public Remboursement refuserRemboursement(String remboursementId, String motif) {
        exerciceService.requireExerciceEnCours();
        Remboursement remboursement = remboursementRepository.findById(remboursementId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPAYMENT_NOT_FOUND));

        if (!"en_attente_tr".equals(remboursement.getStatut())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", remboursement.getStatut());
        }

        remboursement.setStatut("refuse_tr");
        // Montré au membre : un refus sans motif l'oblige à aller demander (tâche T15).
        remboursement.setMotifRefus(motif);
        Remboursement saved = remboursementRepository.save(remboursement);

        log.info("[NOTIFICATION - TRESORIER] Remboursement {} refusé (montant: {}, prêt: {}).",
                remboursementId, remboursement.getMontant(),
                remboursement.getPret() != null ? remboursement.getPret().getId() : null);

        // Evenement precis pour les ecrans ouverts (tache T12) : le membre concerne est
        // celui de l'emprunt, et non le tresorier qui valide.
        notifier.publish(DataChangeType.REPAYMENT_REFUSED,
                remboursement.getPret() == null || remboursement.getPret().getMembre() == null
                        ? null : remboursement.getPret().getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.REMBOURSEMENT_REFUSE, "remboursement", saved.getId(),
                remboursement.getPret() == null || remboursement.getPret().getMembre() == null
                        ? null : remboursement.getPret().getMembre().getId(), remboursement.getMontant());
        return saved;
    }

    @Scheduled(cron = "0 0 0 * * ?") // Exécuté tous les jours à minuit
    public void verifierEcheancesEtNotifier() {
        verifierEcheancesEtNotifierDetail();
    }

    /**
     * Vérifie les prêts arrivés à échéance selon l'horloge applicative (réelle ou simulée).
     */
    public Map<String, Object> verifierEcheancesEtNotifierDetail() {
        List<Pret> prets = pretRepository.findAll();
        LocalDateTime now = simulationClock.now();
        List<Map<String, Object>> echus = new ArrayList<>();

        for (Pret pret : prets) {
            if ("non rembourse".equals(pret.getStatut()) &&
                    (pret.getDateEcheance().isBefore(now) || pret.getDateEcheance().isEqual(now))) {

                log.info("[NOTIFICATION - PRESIDENT] L'échéance du prêt {} de {} pour le membre {} est arrivée (horloge: {}).",
                        pret.getId(), pret.getMontant(), pret.getMembre().getCouriel(), now);
                log.info("[NOTIFICATION - SECRETAIRE_GENERAL] L'échéance du prêt {} de {} pour le membre {} est arrivée (horloge: {}).",
                        pret.getId(), pret.getMontant(), pret.getMembre().getCouriel(), now);
                log.info("[NOTIFICATION - MEMBRE] L'échéance de votre prêt {} de {} est arrivée (horloge: {}).",
                        pret.getId(), pret.getMontant(), now);

                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pretId", pret.getId());
                item.put("montant", pret.getMontant());
                item.put("montantARembourser", pret.getMontantARembourser());
                item.put("dateEcheance", pret.getDateEcheance().toString());
                item.put("membre", pret.getMembre().getCouriel());
                item.put("detteMembre", pret.getMembre().getDette());
                item.put("epargneMembre", pret.getMembre().getEpargne());
                item.put("statut", pret.getStatut());
                echus.add(item);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", echus.isEmpty()
                ? messages.text("success.noLoanDue")
                : messages.text("success.loansDue", Map.of("count", echus.size())));
        result.put("dateActuelle", now.toString());
        result.put("horlogeSimulee", simulationClock.isSimulee());
        result.put("pretsEchus", echus);
        return result;
    }

    public void appliquerPenalite(String pretId) {
        exerciceService.requireExerciceEnCours();
        Pret pret = pretRepository.findById(pretId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOAN_NOT_FOUND));

        if (!"non rembourse".equals(pret.getStatut())) {
            throw new BusinessException(ErrorCode.LOAN_ALREADY_REPAID);
        }

        LocalDateTime now = simulationClock.now();
        if (now.isBefore(pret.getDateEcheance())) {
            throw new BusinessException(ErrorCode.LOAN_NOT_DUE, "dueDate", pret.getDateEcheance());
        }

        ParametresGeneraux params = parametresGenerauxService.getParametres();
        BigDecimal penaliteFixe = params.getMontantPenaliteRetard() != null ? params.getMontantPenaliteRetard() : BigDecimal.ZERO;

        Membre membre = pret.getMembre();
        BigDecimal montantRestant = membre.getDette() != null ? membre.getDette() : BigDecimal.ZERO;

        BigDecimal tauxInteret = params.getTauxInteretEmprunts() != null ? params.getTauxInteretEmprunts() : BigDecimal.ZERO;
        BigDecimal interetCalcule = montantRestant.multiply(tauxInteret).setScale(2, java.math.RoundingMode.HALF_UP);

        BigDecimal montantADeduire = penaliteFixe.add(interetCalcule);

        BigDecimal epargneActuelle = membre.getEpargne() != null ? membre.getEpargne() : BigDecimal.ZERO;
        if (epargneActuelle.compareTo(montantADeduire) < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_SAVINGS, "available", epargneActuelle);
        }

        membre.setEpargne(epargneActuelle.subtract(montantADeduire));
        membreRepository.save(membre);

        BigDecimal caisseEpargnes = params.getCaisseEpargnes() != null ? params.getCaisseEpargnes() : BigDecimal.ZERO;
        params.setCaisseEpargnes(caisseEpargnes.subtract(montantADeduire));
        parametresGenerauxRepository.save(params);

        log.info("[PENALITE - APPLICATION] Pénalité de retard appliquée pour l'emprunt {} du membre {}. Montant déduit de l'épargne: {} (Pénalité fixe: {}, Intérêts de retard: {}). Épargne restante: {}.",
                pretId, membre.getCouriel(), montantADeduire, penaliteFixe, interetCalcule, membre.getEpargne());
        // Journal des operations (tache T13) : une penalite prend de l'argent sur l'epargne d'un
        // membre, c'est exactement le genre d'acte que le commissaire aux comptes doit pouvoir
        // retrouver.
        journal.record(ActionJournal.PENALITE_APPLIQUEE, "pret", pretId, membre.getId(), montantADeduire);
    }
}
