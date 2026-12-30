package com.mutuelle.api.service;

import com.mutuelle.api.dto.EligibilityResponse;
import com.mutuelle.api.dto.SoldeTotalResponse;
import com.mutuelle.api.entity.*;
import com.mutuelle.api.event.DataChangeNotifier;
import com.mutuelle.api.event.DataChangeType;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.security.CurrentAccount;
import com.mutuelle.api.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class SortieService {

    @Autowired
    private SortieRepository sortieRepository;

    @Autowired
    private OperationReceiptService recus;

    @Autowired
    private DataChangeNotifier notifier;

    @Autowired
    private AuditService journal;

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private ParametresAideRepository parametresAideRepository;

    @Autowired
    private ParametresGenerauxRepository parametresGenerauxRepository;

    @Autowired
    private ParametresGenerauxService parametresGenerauxService;

    @Autowired
    private PretRepository pretRepository;

    @Autowired
    private ExerciceService exerciceService;

    @Autowired
    private CurrentAccount currentAccount;

    @Autowired
    private Messages messages;

    @Autowired
    private NotificationEvents evenements;

    public SoldeTotalResponse obtenirSoldeTotal(String membreId) {
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        BigDecimal epargne = membre.getEpargne() != null ? membre.getEpargne() : BigDecimal.ZERO;
        BigDecimal interet = membre.getInteret() != null ? membre.getInteret() : BigDecimal.ZERO;
        BigDecimal soldeTotal = epargne.add(interet);

        return SoldeTotalResponse.builder()
                .epargne(epargne)
                .interet(interet)
                .soldeTotal(soldeTotal)
                .build();
    }

    public EligibilityResponse verifierEligibiliteAide(String membreId) {
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        // Compte désactivé (tâche T20) : comme pour le prêt, le refus est dit avant tout autre
        // motif. Sans cela, la demande échouerait ici pour solidarité non soldée — vrai, mais
        // le membre chercherait à verser sa solidarité sans comprendre que son compte est
        // désactivé.
        if (membre.estDesactive()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DEACTIVATED);
        }

        boolean isInscriptionPayee = membre.getInscriptionPayee() != null && membre.getInscriptionPayee();
        boolean isSolidaritePayee = membre.getSolidaritePayee() != null && membre.getSolidaritePayee();

        if (!isInscriptionPayee && !isSolidaritePayee) {
            return EligibilityResponse.builder()
                    .eligible(false)
                    .message(messages.text("eligibility.aid.registrationAndSolidarityDue"))
                    .build();
        }
        if (!isInscriptionPayee) {
            return EligibilityResponse.builder()
                    .eligible(false)
                    .message(messages.text("eligibility.aid.registrationDue"))
                    .build();
        }
        if (!isSolidaritePayee) {
            return EligibilityResponse.builder()
                    .eligible(false)
                    .message(messages.text("eligibility.aid.solidarityDue"))
                    .build();
        }

        return EligibilityResponse.builder()
                .eligible(true)
                .message(messages.text("eligibility.aid.allowed"))
                .build();
    }

    public List<ParametresAide> obtenirRaisonsAidesExistantes() {
        return parametresAideRepository.findAll();
    }

    public List<Sortie> obtenirSortiesDuMembre(String membreId) {
        return sortieRepository.findByMembreId(membreId);
    }

    public List<Pret> obtenirPretsDuMembre(String membreId) {
        return pretRepository.findByMembreIdOrderByDatePretDesc(membreId);
    }

    public List<Sortie> obtenirToutesSorties() {
        return sortieRepository.findAllByOrderByDateSortieDesc();
    }

    public List<Sortie> obtenirSortiesEnAttenteSg() {
        return sortieRepository.findByStatutOrderByDateSortieDesc(StatutSortie.en_attente_secretaire_general);
    }

    public List<Sortie> obtenirSortiesEnAttenteTr() {
        return sortieRepository.findByStatutOrderByDateSortieDesc(StatutSortie.en_attente_tresorier);
    }

    @Transactional
    public Sortie demanderAide(String membreId, String typeAide, ChoixDePaiement choix) {
        currentAccount.requireSelfOrBoard(membreId);
        Exercice exercice = exerciceService.requireExerciceEnCours();
        EligibilityResponse eligibility = verifierEligibiliteAide(membreId);
        if (!eligibility.isEligible()) {
            throw new BusinessException(ErrorCode.AID_NOT_ELIGIBLE, "reason", eligibility.getMessage());
        }

        ParametresAide aideParam = parametresAideRepository.findByTypeAide(typeAide)
                .orElseThrow(() -> new BusinessException(ErrorCode.AID_TYPE_NOT_FOUND));

        ParametresGeneraux parametres = parametresGenerauxService.getParametres();
        BigDecimal caisseSolidarite = parametres.getCaisseSolidarites() != null ? parametres.getCaisseSolidarites() : BigDecimal.ZERO;

        if (caisseSolidarite.compareTo(aideParam.getMontant()) < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_FUNDS,
                    "required", aideParam.getMontant(), "available", caisseSolidarite);
        }

        Membre membre = membreRepository.findById(membreId).orElseThrow();

        Sortie sortie = Sortie.builder()
                .montant(aideParam.getMontant())
                .membre(membre)
                .exercice(exercice)
                .raison("aide_" + typeAide)
                .statut(StatutSortie.en_attente_secretaire_general)
                .build();
        // Le moyen de paiement choisi, enregistre avec l'operation (tache T19) : le jour ou
        // une somme manque, il faut pouvoir dire par ou l'argent devait passer.
        choix.appliquerA(sortie);


        Sortie saved = sortieRepository.save(sortie);
        log.info("[SORTIE - CRÉATION] Nouvelle demande d'aide créée pour le membre {} (type: {}, montant: {}). Statut initial: {}",
                membre.getCouriel(), typeAide, aideParam.getMontant(), saved.getStatut());
        evenements.demandeRecue(IntitulePoste.SECRETAIRE_GENERAL, membre, "aide", aideParam.getMontant());
        // Reçu au membre, avec le lien « Ce n'est pas moi » (tâche T11) : une protection
        // qu'on ne peut pas constater ne sert qu'à ceux qui la contournent.
        recus.emettre(membre, TypeOperation.SORTIE, saved.getId(), aideParam.getMontant(), "aide");
        notifier.publish(DataChangeType.DISBURSEMENT_REQUESTED, membre.getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.SORTIE_DEMANDEE, "sortie", saved.getId(), membre.getId(), aideParam.getMontant());

        return saved;
    }

    public EligibilityResponse verifierEligibilitePret(String membreId) {
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        // Compte désactivé (tâche T20) : il peut encore PAYER — c'est ainsi qu'il en sortira —
        // mais plus rien DEMANDER. Dit explicitement, et non masqué derrière le refus pour
        // solidarité non soldée : le membre doit savoir dans quelle situation il est.
        if (membre.estDesactive()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DEACTIVATED);
        }

        ParametresGeneraux parametres = parametresGenerauxService.getParametres();
        Integer facteurEmprunt = parametres.getFacteurEmprunt();
        BigDecimal montantMaximum = calculerMontantMaximumPret(membre, facteurEmprunt);

        boolean isInscriptionPayee = membre.getInscriptionPayee() != null && membre.getInscriptionPayee();
        boolean isSolidaritePayee = membre.getSolidaritePayee() != null && membre.getSolidaritePayee();
        boolean isDetteSolidariteNulle = membre.getDetteSolidarite() == null || membre.getDetteSolidarite().compareTo(BigDecimal.ZERO) == 0;
        boolean isDetteInscriptionNulle = membre.getDetteInscription() == null || membre.getDetteInscription().compareTo(BigDecimal.ZERO) == 0;

        boolean hasNoUnpaidLoan = membre.getDette() == null || membre.getDette().compareTo(BigDecimal.ZERO) == 0;

        StringBuilder reason = new StringBuilder();
        if (!isInscriptionPayee) {
            reason.append(messages.text("eligibility.loan.registrationDue")).append(' ');
        }
        if (!isSolidaritePayee) {
            reason.append(messages.text("eligibility.loan.solidarityDue")).append(' ');
        }
        if (!isDetteSolidariteNulle) {
            reason.append(messages.text("eligibility.loan.solidarityBalanceDue")).append(' ');
        }
        if (!isDetteInscriptionNulle) {
            reason.append(messages.text("eligibility.loan.registrationBalanceDue")).append(' ');
        }
        if (!hasNoUnpaidLoan) {
            reason.append(messages.text("eligibility.loan.activeLoan")).append(' ');
        }

        if (reason.length() > 0) {
            return EligibilityResponse.builder()
                    .eligible(false)
                    .message(reason.toString().trim())
                    .montantMaximum(montantMaximum)
                    .facteurEmprunt(facteurEmprunt)
                    .build();
        }

        return EligibilityResponse.builder()
                .eligible(true)
                .message(messages.text("eligibility.loan.allowed"))
                .montantMaximum(montantMaximum)
                .facteurEmprunt(facteurEmprunt)
                .build();
    }

    /**
     * Montant maximum = épargne du membre × facteur d'emprunt (paramètres généraux).
     */
    private BigDecimal calculerMontantMaximumPret(Membre membre, Integer facteurEmprunt) {
        BigDecimal epargneActuelle = membre.getEpargne() != null ? membre.getEpargne() : BigDecimal.ZERO;
        int facteur = facteurEmprunt != null ? facteurEmprunt : 0;
        return epargneActuelle.multiply(BigDecimal.valueOf(facteur));
    }

    @Transactional
    public Sortie demanderPret(String membreId, BigDecimal montant, ChoixDePaiement choix) {
        currentAccount.requireSelfOrBoard(membreId);
        Exercice exercice = exerciceService.requireExerciceEnCours();

        // Compte désactivé (tâche T20) : dit avant tout le reste. Un compte désactivé échouerait
        // de toute façon sur l'éligibilité — sa solidarité n'est pas soldée — mais le message
        // parlerait de solidarité et non de la situation réelle du compte.
        if (membreRepository.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND))
                .estDesactive()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DEACTIVATED);
        }

        EligibilityResponse eligibility = verifierEligibilitePret(membreId);
        if (!eligibility.isEligible()) {
            throw new BusinessException(ErrorCode.LOAN_NOT_ELIGIBLE, "reason", eligibility.getMessage());
        }

        Membre membre = membreRepository.findById(membreId).orElseThrow();
        ParametresGeneraux parametres = parametresGenerauxService.getParametres();

        BigDecimal maxPret = calculerMontantMaximumPret(membre, parametres.getFacteurEmprunt());
        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.AMOUNT_TOO_LOW, "min", BigDecimal.ZERO);
        }
        // Bornes reglees par la mutuelle, avant la limite personnelle (epargne x facteur).
        AmountLimits.requireWholeFrancs(montant);
        AmountLimits.requireAtLeast(montant, parametres.getMontantMinEmprunt());
        AmountLimits.requireAtMost(montant, parametres.getMontantMaxEmprunt());

        if (montant.compareTo(maxPret) > 0) {
            throw new BusinessException(ErrorCode.AMOUNT_TOO_HIGH, "max", maxPret);
        }

        BigDecimal caisseEpargnes = parametres.getCaisseEpargnes() != null ? parametres.getCaisseEpargnes() : BigDecimal.ZERO;
        if (caisseEpargnes.compareTo(montant) < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_FUNDS,
                    "required", montant, "available", caisseEpargnes);
        }

        Sortie sortie = Sortie.builder()
                .montant(montant)
                .membre(membre)
                .exercice(exercice)
                .raison("pret")
                .statut(StatutSortie.en_attente_secretaire_general)
                .build();
        // Le moyen de paiement choisi, enregistre avec l'operation (tache T19) : le jour ou
        // une somme manque, il faut pouvoir dire par ou l'argent devait passer.
        choix.appliquerA(sortie);


        Sortie saved = sortieRepository.save(sortie);
        log.info("[SORTIE - CRÉATION PRÊT] Nouvelle demande de prêt créée pour le membre {} (montant: {}). Statut initial: {}",
                membre.getCouriel(), montant, saved.getStatut());
        evenements.demandeRecue(IntitulePoste.SECRETAIRE_GENERAL, membre, "pret", montant);
        // Reçu au membre, avec le lien « Ce n'est pas moi » (tâche T11) : une protection
        // qu'on ne peut pas constater ne sert qu'à ceux qui la contournent.
        recus.emettre(membre, TypeOperation.SORTIE, saved.getId(), montant, "pret");
        notifier.publish(DataChangeType.DISBURSEMENT_REQUESTED, membre.getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.SORTIE_DEMANDEE, "sortie", saved.getId(), membre.getId(), montant);

        return saved;
    }

    @Transactional
    public Sortie demanderRetrait(String membreId, BigDecimal montant, ChoixDePaiement choix) {
        currentAccount.requireSelfOrBoard(membreId);
        Exercice exercice = exerciceService.requireExerciceEnCours();
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        // Compte désactivé (tâche T20) : il peut encore PAYER — c'est ainsi qu'il en sortira —
        // mais plus rien DEMANDER. Dit explicitement, et non masqué derrière le refus pour
        // solidarité non soldée : le membre doit savoir dans quelle situation il est.
        if (membre.estDesactive()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DEACTIVATED);
        }

        BigDecimal epargneActuelle = membre.getEpargne() != null ? membre.getEpargne() : BigDecimal.ZERO;

        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.AMOUNT_TOO_LOW, "min", BigDecimal.ZERO);
        }
        // Bornes reglees par la mutuelle, avant la limite de l'epargne disponible.
        ParametresGeneraux limites = parametresGenerauxService.getParametres();
        AmountLimits.requireWholeFrancs(montant);
        AmountLimits.requireAtLeast(montant, limites.getMontantMinRetrait());
        AmountLimits.requireAtMost(montant, limites.getMontantMaxRetrait());

        if (montant.compareTo(epargneActuelle) > 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_SAVINGS, "available", epargneActuelle);
        }

        Sortie sortie = Sortie.builder()
                .montant(montant)
                .membre(membre)
                .exercice(exercice)
                .raison("retrait")
                .statut(StatutSortie.en_attente_secretaire_general)
                .build();
        // Le moyen de paiement choisi, enregistre avec l'operation (tache T19) : le jour ou
        // une somme manque, il faut pouvoir dire par ou l'argent devait passer.
        choix.appliquerA(sortie);


        Sortie saved = sortieRepository.save(sortie);
        log.info("[SORTIE - CRÉATION RETRAIT] Nouvelle demande de retrait créée pour le membre {} (montant: {}). Statut initial: {}",
                membre.getCouriel(), montant, saved.getStatut());
        evenements.demandeRecue(IntitulePoste.SECRETAIRE_GENERAL, membre, "retrait", montant);
        // Reçu au membre, avec le lien « Ce n'est pas moi » (tâche T11) : une protection
        // qu'on ne peut pas constater ne sert qu'à ceux qui la contournent.
        recus.emettre(membre, TypeOperation.SORTIE, saved.getId(), montant, "retrait");
        notifier.publish(DataChangeType.DISBURSEMENT_REQUESTED, membre.getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.SORTIE_DEMANDEE, "sortie", saved.getId(), membre.getId(), montant);

        return saved;
    }

    /**
     * Annulation par le membre lui-même, tant qu'aucun des deux niveaux n'a tranché (tâche T15).
     *
     * <p><b>Réservée au demandeur, le bureau compris</b> : annuler n'est pas refuser. Une fois
     * que le trésorier a accepté, l'argent est engagé et il n'y a plus rien à annuler.</p>
     */
    @Transactional
    public Sortie annulerSortie(String sortieId) {
        Sortie sortie = sortieRepository.findById(sortieId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISBURSEMENT_NOT_FOUND));
        currentAccount.requireSelf(sortie.getMembre() == null ? null : sortie.getMembre().getId());

        if (sortie.getStatut() != StatutSortie.en_attente_secretaire_general
                && sortie.getStatut() != StatutSortie.en_attente_tresorier) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", sortie.getStatut());
        }

        String statutAvant = sortie.getStatut().name();
        sortie.setStatut(StatutSortie.annule);
        Sortie saved = sortieRepository.save(sortie);
        notifier.publish(DataChangeType.DISBURSEMENT_REFUSED,
                sortie.getMembre() == null ? null : sortie.getMembre().getId(), saved.getId());
        journal.record(ActionJournal.SORTIE_ANNULEE, "sortie", saved.getId(),
                sortie.getMembre() == null ? null : sortie.getMembre().getId(),
                sortie.getMontant(), statutAvant, StatutSortie.annule.name());
        return saved;
    }

    @Transactional
    public Sortie accepterSg(String sortieId) {
        exerciceService.requireExerciceEnCours();
        Sortie sortie = sortieRepository.findById(sortieId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISBURSEMENT_NOT_FOUND));

        if (sortie.getStatut() != StatutSortie.en_attente_secretaire_general) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", sortie.getStatut());
        }

        // Retenu avant la modification : le journal doit dire d'ou l'on vient (tache T13).
        String statutAvant = sortie.getStatut().name();
        sortie.setStatut(StatutSortie.en_attente_tresorier);
        Sortie saved = sortieRepository.save(sortie);
        log.info("[SORTIE - VALIDATION SG] La demande d'aide {} a été acceptée par le SG. Statut actuel: {}",
                sortieId, saved.getStatut());
        // Evenement precis pour les ecrans ouverts (tache T12) : le membre concerne est
        // celui de la sortie, et non celui qui valide.
        notifier.publish(DataChangeType.DISBURSEMENT_VALIDATED,
                sortie.getMembre() == null ? null : sortie.getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.SORTIE_ACCEPTEE_PAR_SG, "sortie", saved.getId(),
                sortie.getMembre() == null ? null : sortie.getMembre().getId(),
                sortie.getMontant(), statutAvant, saved.getStatut().name());
        return saved;
    }

    @Transactional
    public Sortie refuserSg(String sortieId, String motif) {
        exerciceService.requireExerciceEnCours();
        Sortie sortie = sortieRepository.findById(sortieId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISBURSEMENT_NOT_FOUND));

        if (sortie.getStatut() != StatutSortie.en_attente_secretaire_general) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", sortie.getStatut());
        }

        // Retenu avant la modification : le journal doit dire d'ou l'on vient (tache T13).
        String statutAvant = sortie.getStatut().name();
        sortie.setStatut(StatutSortie.refuse_par_sg_refuse_par_tr);
        // Montré au membre : un refus sans motif l'oblige à aller demander (tâche T15).
        sortie.setMotifRefus(motif);
        Sortie saved = sortieRepository.save(sortie);
        log.info("[SORTIE - REFUS SG] La demande d'aide {} a été refusée par le SG. Statut actuel: {}",
                sortieId, saved.getStatut());
        // Evenement precis pour les ecrans ouverts (tache T12) : le membre concerne est
        // celui de la sortie, et non celui qui valide.
        notifier.publish(DataChangeType.DISBURSEMENT_REFUSED,
                sortie.getMembre() == null ? null : sortie.getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.SORTIE_REFUSEE_PAR_SG, "sortie", saved.getId(),
                sortie.getMembre() == null ? null : sortie.getMembre().getId(),
                sortie.getMontant(), statutAvant, saved.getStatut().name());
        return saved;
    }

    @Transactional
    public Sortie accepterTr(String sortieId) {
        exerciceService.requireExerciceEnCours();
        Sortie sortie = sortieRepository.findById(sortieId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISBURSEMENT_NOT_FOUND));

        if (sortie.getStatut() != StatutSortie.en_attente_tresorier) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", sortie.getStatut());
        }

        // Retenu avant la modification : le journal doit dire d'ou l'on vient (tache T13).
        String statutAvant = sortie.getStatut().name();
        sortie.setStatut(StatutSortie.accepte_par_sg_accepte_par_tr);
        Sortie saved = sortieRepository.save(sortie);
        log.info("[SORTIE - VALIDATION TRÉSO] La sortie {} a été acceptée par le Trésorier. Statut actuel: {}",
                sortieId, saved.getStatut());

        // Pour un emprunt, la séquence s'arrête ici : décaissement + enregistrement du prêt.
        if (saved.getRaison() != null && "pret".equals(saved.getRaison())) {
            finaliserEmprunt(saved);
        }

        // Evenement precis pour les ecrans ouverts (tache T12) : le membre concerne est
        // celui de la sortie, et non celui qui valide.
        notifier.publish(DataChangeType.DISBURSEMENT_VALIDATED,
                sortie.getMembre() == null ? null : sortie.getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.SORTIE_ACCEPTEE_PAR_TRESORIER, "sortie", saved.getId(),
                sortie.getMembre() == null ? null : sortie.getMembre().getId(),
                sortie.getMontant(), statutAvant, saved.getStatut().name());
        return saved;
    }

    @Transactional
    public Sortie refuserTr(String sortieId, String motif) {
        exerciceService.requireExerciceEnCours();
        Sortie sortie = sortieRepository.findById(sortieId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISBURSEMENT_NOT_FOUND));

        if (sortie.getStatut() != StatutSortie.en_attente_tresorier) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", sortie.getStatut());
        }

        // Retenu avant la modification : le journal doit dire d'ou l'on vient (tache T13).
        String statutAvant = sortie.getStatut().name();
        sortie.setStatut(StatutSortie.accepte_par_sg_refuse_par_tr);
        // Montré au membre : un refus sans motif l'oblige à aller demander (tâche T15).
        sortie.setMotifRefus(motif);
        Sortie saved = sortieRepository.save(sortie);
        log.info("[SORTIE - REFUS TRÉSO] La sortie {} a été refusée par le Trésorier. Statut actuel: {}",
                sortieId, saved.getStatut());
        // Evenement precis pour les ecrans ouverts (tache T12) : le membre concerne est
        // celui de la sortie, et non celui qui valide.
        notifier.publish(DataChangeType.DISBURSEMENT_REFUSED,
                sortie.getMembre() == null ? null : sortie.getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.SORTIE_REFUSEE_PAR_TRESORIER, "sortie", saved.getId(),
                sortie.getMembre() == null ? null : sortie.getMembre().getId(),
                sortie.getMontant(), statutAvant, saved.getStatut().name());
        return saved;
    }

    /**
     * Effets métier d'un emprunt validé par le trésorier :
     * caisse épargnes, table prets, dette membre, répartition des intérêts.
     */
    private void finaliserEmprunt(Sortie sortie) {
        ParametresGeneraux parametres = parametresGenerauxService.getParametres();
        BigDecimal caisseEpargnes = parametres.getCaisseEpargnes() != null ? parametres.getCaisseEpargnes() : BigDecimal.ZERO;

        BigDecimal montantPret = sortie.getMontant();
        BigDecimal tauxInteret = parametres.getTauxInteretEmprunts();
        BigDecimal interets = montantPret.multiply(tauxInteret).setScale(0, RoundingMode.DOWN);

        BigDecimal montantADeduire = montantPret.subtract(interets);
        parametres.setCaisseEpargnes(caisseEpargnes.subtract(montantADeduire));
        parametresGenerauxRepository.save(parametres);
        log.info("[EMPRUNT - CAISSE] {} retiré (intérêts déduits {}) de la caisse d'épargne. Nouveau solde: {}",
                montantPret, interets, parametres.getCaisseEpargnes());

        LocalDateTime dateEcheance = LocalDateTime.now().plusMonths(parametres.getDureeMaximaleEmprunt());
        // Le membre rembourse uniquement le capital prêté (les intérêts sont redistribués aux épargnants).
        BigDecimal montantARembourser = montantPret;

        List<Membre> tousMembres = membreRepository.findAll();
        BigDecimal totalEpargneAutres = BigDecimal.ZERO;
        List<Membre> beneficiaires = new ArrayList<>();
        for (Membre m : tousMembres) {
            if (!m.getId().equals(sortie.getMembre().getId())
                    && m.getEpargne() != null
                    && m.getEpargne().compareTo(BigDecimal.ZERO) > 0) {
                totalEpargneAutres = totalEpargneAutres.add(m.getEpargne());
                beneficiaires.add(m);
            }
        }

        Map<String, BigDecimal> listeCreatiers = new LinkedHashMap<>();
        if (totalEpargneAutres.compareTo(BigDecimal.ZERO) > 0) {
            for (Membre m : beneficiaires) {
                BigDecimal part = m.getEpargne().divide(totalEpargneAutres, 15, RoundingMode.HALF_UP);
                listeCreatiers.put(m.getId(), part);
            }
        }

        Pret newPret = Pret.builder()
                .id(java.util.UUID.randomUUID().toString())
                .montant(montantPret)
                .datePret(LocalDateTime.now())
                .membre(sortie.getMembre())
                .exercice(sortie.getExercice())
                .raison("Emprunt")
                .montantARembourser(montantARembourser)
                .dateEcheance(dateEcheance)
                .statut("non rembourse")
                .listeCreatiers(listeCreatiers)
                .build();
        pretRepository.save(newPret);
        log.info("[EMPRUNT - ENREGISTREMENT] Emprunt de {} créé pour {}, à rembourser (capital): {}, échéance: {}, créanciers: {}",
                montantPret, sortie.getMembre().getCouriel(), montantARembourser, dateEcheance, listeCreatiers);

        Membre emprunteur = sortie.getMembre();
        BigDecimal detteActuelle = emprunteur.getDette() != null ? emprunteur.getDette() : BigDecimal.ZERO;
        emprunteur.setDette(detteActuelle.add(montantPret));
        membreRepository.save(emprunteur);
        log.info("[EMPRUNT - DETTE] Dette du membre {} mise à jour : {}",
                emprunteur.getCouriel(), emprunteur.getDette());

        if (totalEpargneAutres.compareTo(BigDecimal.ZERO) > 0) {
            for (Membre m : beneficiaires) {
                BigDecimal part = listeCreatiers.get(m.getId());
                BigDecimal partInteret = part.multiply(interets).setScale(2, RoundingMode.HALF_UP);
                BigDecimal currentInteret = m.getInteret() != null ? m.getInteret() : BigDecimal.ZERO;
                m.setInteret(currentInteret.add(partInteret));
                membreRepository.save(m);
                log.info("[EMPRUNT - RÉPARTITION INTÉRÊT] {} ajouté aux intérêts du membre {} (part: {})",
                        partInteret, m.getCouriel(), part);
            }
        }
    }

    @Transactional
    public Sortie confirmerMembre(String sortieId) {
        exerciceService.requireExerciceEnCours();
        Sortie sortie = sortieRepository.findById(sortieId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISBURSEMENT_NOT_FOUND));
        // Seul le destinataire confirme avoir reçu son argent : sans ce contrôle, n'importe
        // quel membre connecté pouvait confirmer la sortie d'un autre.
        currentAccount.requireSelfOrBoard(sortie.getMembre() != null ? sortie.getMembre().getId() : null);

        if (sortie.getRaison() != null && "pret".equals(sortie.getRaison())) {
            throw new BusinessException(ErrorCode.CONFIRMATION_NOT_REQUIRED);
        }

        if (sortie.getStatut() != StatutSortie.accepte_par_sg_accepte_par_tr) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", sortie.getStatut());
        }

        sortie.setStatut(StatutSortie.recue_par_membre);
        Sortie saved = sortieRepository.save(sortie);
        log.info("[SORTIE - CONFIRMATION MEMBRE] Le membre a confirmé la réception de la sortie {}. Statut actuel: {}",
                sortieId, saved.getStatut());

        if (sortie.getRaison() != null && sortie.getRaison().startsWith("aide_")) {
            ParametresGeneraux parametres = parametresGenerauxService.getParametres();
            BigDecimal caisseSolidarite = parametres.getCaisseSolidarites() != null ? parametres.getCaisseSolidarites() : BigDecimal.ZERO;
            parametres.setCaisseSolidarites(caisseSolidarite.subtract(sortie.getMontant()));
            parametresGenerauxRepository.save(parametres);
            log.info("[SORTIE - MISE À JOUR CAISSE] Montant de {} retiré de la caisse de solidarité. Nouveau solde caisse: {}",
                    sortie.getMontant(), parametres.getCaisseSolidarites());
        } else if (sortie.getRaison() != null && "retrait".equals(sortie.getRaison())) {
            ParametresGeneraux parametres = parametresGenerauxService.getParametres();
            BigDecimal caisseEpargnes = parametres.getCaisseEpargnes() != null ? parametres.getCaisseEpargnes() : BigDecimal.ZERO;

            BigDecimal montantRetrait = sortie.getMontant();
            parametres.setCaisseEpargnes(caisseEpargnes.subtract(montantRetrait));
            parametresGenerauxRepository.save(parametres);
            log.info("[SORTIE - MISE À JOUR CAISSE RETRAIT] Retrait : {} retiré de la caisse d'épargne. Nouveau solde caisse: {}",
                    montantRetrait, parametres.getCaisseEpargnes());

            Membre membre = sortie.getMembre();
            BigDecimal epargneInitiale = membre.getEpargne() != null ? membre.getEpargne() : BigDecimal.ZERO;
            BigDecimal interetInitial = membre.getInteret() != null ? membre.getInteret() : BigDecimal.ZERO;

            BigDecimal nouveauEpargne = epargneInitiale.subtract(montantRetrait);
            BigDecimal nouveauInteret = BigDecimal.ZERO;
            if (epargneInitiale.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal part = montantRetrait.divide(epargneInitiale, 15, RoundingMode.HALF_UP);
                BigDecimal diminutionInterets = interetInitial.multiply(part);
                nouveauInteret = interetInitial.subtract(diminutionInterets);
                if (nouveauInteret.compareTo(BigDecimal.ZERO) < 0) {
                    nouveauInteret = BigDecimal.ZERO;
                }
            }

            membre.setEpargne(nouveauEpargne);
            membre.setInteret(nouveauInteret.setScale(2, RoundingMode.HALF_UP));
            membreRepository.save(membre);
            log.info("[SORTIE - RETRAIT MEMBRE] Membre {} : nouveau solde épargne = {}, nouveau solde intérêt = {}",
                    membre.getCouriel(), membre.getEpargne(), membre.getInteret());
        }

        return saved;
    }
}
