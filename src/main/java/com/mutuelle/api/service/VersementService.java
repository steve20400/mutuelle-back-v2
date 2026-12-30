package com.mutuelle.api.service;

import com.mutuelle.api.entity.*;
import com.mutuelle.api.event.DataChangeNotifier;
import com.mutuelle.api.event.DataChangeType;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.entity.IntitulePoste;
import com.mutuelle.api.security.CurrentAccount;
import com.mutuelle.api.security.TransactionSecurity;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import com.mutuelle.api.repository.VersementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional
public class VersementService {

    private static final Logger log = LoggerFactory.getLogger(VersementService.class);

    @Autowired
    private VersementRepository versementRepository;

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private ParametresGenerauxService parametresGenerauxService;

    @Autowired
    private ParametresGenerauxRepository parametresGenerauxRepository;

    @Autowired
    private ExerciceService exerciceService;

    @Autowired
    private CurrentAccount currentAccount;

    @Autowired
    private NotificationEvents evenements;

    @Autowired
    private TransactionSecurity transactionSecurity;

    @Autowired
    private OperationReceiptService recus;

    @Autowired
    private DataChangeNotifier notifier;

    @Autowired
    private AuditService journal;

    public Versement demanderInscription(String membreId, BigDecimal montant, ChoixDePaiement choix) {
        currentAccount.requireSelfOrBoard(membreId);
        // Au-dessus du seuil réglé en assemblée, l'opération devient sensible et réclame
        // en plus le code reçu par courriel (tâche T11) : c'est la somme qui fait le dégât,
        // pas le nom de l'opération.
        transactionSecurity.requireSensitiveIfAbove(montant);
        Exercice exercice = exerciceService.requireExerciceEnCours();
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        BigDecimal montantRequis = membre.getDetteInscription();
        if (montantRequis == null) {
            montantRequis = BigDecimal.ZERO;
        }
        if (montantRequis.compareTo(BigDecimal.ZERO) <= 0 || Boolean.TRUE.equals(membre.getInscriptionPayee())) {
            throw new BusinessException(ErrorCode.REGISTRATION_ALREADY_SETTLED);
        }

        if (montant == null || montant.compareTo(montantRequis) != 0) {
            throw new BusinessException(ErrorCode.AMOUNT_MISMATCH, "expected", montantRequis);
        }

        Versement versement = Versement.builder()
                .montant(montant)
                .membre(membre)
                .exercice(exercice)
                .raison(RaisonVersement.inscription)
                .statut(StatutVersement.en_attente)
                .description("Paiement de l'inscription")
                .build();
        // Le moyen de paiement choisi, enregistre avec l'operation (tache T19) : le jour ou
        // une somme manque, il faut pouvoir dire par ou l'argent devait passer.
        choix.appliquerA(versement);


        Versement saved = versementRepository.save(versement);

        evenements.demandeRecue(IntitulePoste.TRESORIER, membre, "inscription", montant);
        // Evenement precis pour les ecrans ouverts (tache T12) : type, membre concerne et
        // identifiant de l'operation, sans aucune donnee personnelle ni montant.
        notifier.publish(DataChangeType.PAYMENT_REQUESTED, membre.getId(), saved.getId());
        // Reçu au membre, avec le lien « Ce n'est pas moi » (tâche T11) : une protection
        // qu'on ne peut pas constater ne sert qu'à ceux qui la contournent.
        recus.emettre(membre, TypeOperation.VERSEMENT, saved.getId(), montant, "inscription");
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.VERSEMENT_DEMANDE, "versement", saved.getId(), membre.getId(), montant);

        return saved;
    }

    public Versement demanderSolidarite(String membreId, BigDecimal montant, ChoixDePaiement choix) {
        currentAccount.requireSelfOrBoard(membreId);
        // Au-dessus du seuil réglé en assemblée, l'opération devient sensible et réclame
        // en plus le code reçu par courriel (tâche T11) : c'est la somme qui fait le dégât,
        // pas le nom de l'opération.
        transactionSecurity.requireSensitiveIfAbove(montant);
        Exercice exercice = exerciceService.requireExerciceEnCours();
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        // Le maximum est la dette de solidarité, vérifiée plus bas : seul le minimum est réglé.
        AmountLimits.requireWholeFrancs(montant);
        AmountLimits.requireAtLeast(montant, parametresGenerauxService.getParametres().getMontantMinSolidarite());

        BigDecimal detteActuelle = membre.getDetteSolidarite();
        if (detteActuelle == null) {
            detteActuelle = BigDecimal.ZERO;
        }

        if (montant.compareTo(detteActuelle) > 0) {
            throw new BusinessException(ErrorCode.AMOUNT_TOO_HIGH, "max", detteActuelle);
        }

        Versement versement = Versement.builder()
                .montant(montant)
                .membre(membre)
                .exercice(exercice)
                .raison(RaisonVersement.solidarite)
                .statut(StatutVersement.en_attente)
                .description("Paiement de la solidarité")
                .build();
        // Le moyen de paiement choisi, enregistre avec l'operation (tache T19) : le jour ou
        // une somme manque, il faut pouvoir dire par ou l'argent devait passer.
        choix.appliquerA(versement);


        Versement saved = versementRepository.save(versement);

        evenements.demandeRecue(IntitulePoste.TRESORIER, membre, "solidarite", montant);
        // Evenement precis pour les ecrans ouverts (tache T12) : type, membre concerne et
        // identifiant de l'operation, sans aucune donnee personnelle ni montant.
        notifier.publish(DataChangeType.PAYMENT_REQUESTED, membre.getId(), saved.getId());
        // Reçu au membre, avec le lien « Ce n'est pas moi » (tâche T11) : une protection
        // qu'on ne peut pas constater ne sert qu'à ceux qui la contournent.
        recus.emettre(membre, TypeOperation.VERSEMENT, saved.getId(), montant, "solidarite");
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.VERSEMENT_DEMANDE, "versement", saved.getId(), membre.getId(), montant);

        return saved;
    }

    public Versement demanderEpargne(String membreId, BigDecimal montant, ChoixDePaiement choix) {
        currentAccount.requireSelfOrBoard(membreId);
        // Au-dessus du seuil réglé en assemblée, l'opération devient sensible et réclame
        // en plus le code reçu par courriel (tâche T11) : c'est la somme qui fait le dégât,
        // pas le nom de l'opération.
        transactionSecurity.requireSensitiveIfAbove(montant);
        Exercice exercice = exerciceService.requireExerciceEnCours();
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        AmountLimits.requireWholeFrancs(montant);
        ParametresGeneraux limites = parametresGenerauxService.getParametres();
        AmountLimits.requireAtLeast(montant, limites.getMontantMinEpargne());
        AmountLimits.requireAtMost(montant, limites.getMontantMaxEpargne());

        Versement versement = Versement.builder()
                .montant(montant)
                .membre(membre)
                .exercice(exercice)
                .raison(RaisonVersement.epargne)
                .statut(StatutVersement.en_attente)
                .description("Versement d'épargne")
                .build();
        // Le moyen de paiement choisi, enregistre avec l'operation (tache T19) : le jour ou
        // une somme manque, il faut pouvoir dire par ou l'argent devait passer.
        choix.appliquerA(versement);


        Versement saved = versementRepository.save(versement);

        evenements.demandeRecue(IntitulePoste.TRESORIER, membre, "epargne", montant);
        // Evenement precis pour les ecrans ouverts (tache T12) : type, membre concerne et
        // identifiant de l'operation, sans aucune donnee personnelle ni montant.
        notifier.publish(DataChangeType.PAYMENT_REQUESTED, membre.getId(), saved.getId());
        // Reçu au membre, avec le lien « Ce n'est pas moi » (tâche T11) : une protection
        // qu'on ne peut pas constater ne sert qu'à ceux qui la contournent.
        recus.emettre(membre, TypeOperation.VERSEMENT, saved.getId(), montant, "epargne");
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.VERSEMENT_DEMANDE, "versement", saved.getId(), membre.getId(), montant);

        return saved;
    }

    public List<Versement> obtenirVersementsEnAttente() {
        return versementRepository.findByStatut(StatutVersement.en_attente);
    }

    public List<Versement> obtenirTousVersements() {
        return versementRepository.findAll();
    }

    public List<Versement> obtenirVersementsParRaison(RaisonVersement raison) {
        return versementRepository.findByRaisonOrderByDateVersementDesc(raison);
    }

    public List<Versement> obtenirVersementsDuMembre(String membreId) {
        return versementRepository.findByMembreIdOrderByDateVersementDesc(membreId);
    }

    public List<Versement> obtenirVersementsDuMembreParRaison(String membreId, RaisonVersement raison) {
        return versementRepository.findByMembreIdAndRaisonOrderByDateVersementDesc(membreId, raison);
    }

    public Versement accepterVersement(String versementId) {
        exerciceService.requireExerciceEnCours();
        Versement versement = versementRepository.findById(versementId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));

        if (versement.getStatut() != StatutVersement.en_attente) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", versement.getStatut());
        }

        versement.setStatut(StatutVersement.accepte);
        Versement saved = versementRepository.save(versement);
        evenements.demandeAcceptee(versement.getMembre(), versement.getRaison().name(), versement.getMontant());
        // Evenement precis pour les ecrans ouverts (tache T12) : type, membre concerne et
        // identifiant de l'operation, sans aucune donnee personnelle ni montant.
        notifier.publish(DataChangeType.PAYMENT_VALIDATED,
                versement.getMembre() == null ? null : versement.getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.VERSEMENT_ACCEPTE, "versement", saved.getId(),
                versement.getMembre() == null ? null : versement.getMembre().getId(),
                versement.getMontant(), StatutVersement.en_attente.name(), StatutVersement.accepte.name());

        if (versement.getRaison() == RaisonVersement.inscription) {
            // Mettre à jour le champ 'dette_inscription' du membre en soustrayant le montant du versement
            Membre membre = versement.getMembre();
            BigDecimal detteActuelle = membre.getDetteInscription();
            if (detteActuelle == null) {
                detteActuelle = BigDecimal.ZERO;
            }
            BigDecimal detteRestante = detteActuelle.subtract(versement.getMontant());
            if (detteRestante.compareTo(BigDecimal.ZERO) < 0) {
                detteRestante = BigDecimal.ZERO;
            }
            membre.setDetteInscription(detteRestante);
            if (detteRestante.compareTo(BigDecimal.ZERO) == 0) {
                membre.setInscriptionPayee(true);
            }
            // Recalcule etat (dette solidarité) + persiste inscriptionPayee / detteInscription
            membre.mettreAJourEtat();
            membreRepository.save(membre);

            // Mettre à jour le montant dans la caisse des inscriptions (montant existant + montant du versement)
            ParametresGeneraux parametres = parametresGenerauxService.getParametres();
            BigDecimal caisseActuelle = parametres.getCaisseInscriptions();
            if (caisseActuelle == null) {
                caisseActuelle = BigDecimal.ZERO;
            }
            parametres.setCaisseInscriptions(caisseActuelle.add(versement.getMontant()));
            parametresGenerauxRepository.save(parametres);

            log.info("[NOTIFICATION - TRESORIER] Versement d'inscription d'un montant de {} accepté pour le membre {}. L'inscription est marquée comme payée et la caisse a été mise à jour.",
                    versement.getMontant(), membre.getCouriel());
        } else if (versement.getRaison() == RaisonVersement.solidarite) {
            // Mettre à jour le champ 'dette_solidarite' du membre en soustrayant le montant du versement
            Membre membre = versement.getMembre();
            BigDecimal detteActuelle = membre.getDetteSolidarite();
            if (detteActuelle == null) {
                detteActuelle = BigDecimal.ZERO;
            }
            BigDecimal detteRestante = detteActuelle.subtract(versement.getMontant());
            if (detteRestante.compareTo(BigDecimal.ZERO) < 0) {
                detteRestante = BigDecimal.ZERO;
            }
            membre.setDetteSolidarite(detteRestante);
            if (detteRestante.compareTo(BigDecimal.ZERO) == 0) {
                membre.setSolidaritePayee(true);
            }
            membre.mettreAJourEtat();
            membreRepository.save(membre);

            // Mettre à jour le montant dans la caisse des solidarités (montant existant + montant du versement)
            ParametresGeneraux parametres = parametresGenerauxService.getParametres();
            BigDecimal caisseActuelle = parametres.getCaisseSolidarites();
            if (caisseActuelle == null) {
                caisseActuelle = BigDecimal.ZERO;
            }
            parametres.setCaisseSolidarites(caisseActuelle.add(versement.getMontant()));
            parametresGenerauxRepository.save(parametres);

            log.info("[NOTIFICATION - TRESORIER] Versement de solidarité d'un montant de {} accepté pour le membre {}. Dette restante: {}. Caisse solidarité mise à jour.",
                    versement.getMontant(), membre.getCouriel(), detteRestante);
        } else if (versement.getRaison() == RaisonVersement.epargne) {
            // Mettre à jour le champ 'epargne' du membre en ajoutant le montant du versement
            Membre membre = versement.getMembre();
            BigDecimal epargneActuelle = membre.getEpargne();
            if (epargneActuelle == null) {
                epargneActuelle = BigDecimal.ZERO;
            }
            membre.setEpargne(epargneActuelle.add(versement.getMontant()));
            membreRepository.save(membre);

            // Mettre à jour le montant dans la caisse des epargnes (montant existant + montant du versement)
            ParametresGeneraux parametres = parametresGenerauxService.getParametres();
            BigDecimal caisseActuelle = parametres.getCaisseEpargnes();
            if (caisseActuelle == null) {
                caisseActuelle = BigDecimal.ZERO;
            }
            parametres.setCaisseEpargnes(caisseActuelle.add(versement.getMontant()));
            parametresGenerauxRepository.save(parametres);

            log.info("[NOTIFICATION - TRESORIER] Versement d'épargne d'un montant de {} accepté pour le membre {}. Épargne totale: {}. Caisse épargnes mise à jour.",
                    versement.getMontant(), membre.getCouriel(), membre.getEpargne());
        } else {
            log.info("[NOTIFICATION - TRESORIER] Versement accepté pour la raison {} (Montant: {})", versement.getRaison(), versement.getMontant());
        }

        return saved;
    }

    /**
     * Annulation par le membre lui-même, tant que le trésorier n'a pas validé (tâche T15).
     *
     * <p>Une épargne déclarée par erreur, une inscription payée deux fois : il fallait jusqu'ici
     * demander au trésorier de la refuser, c'est-à-dire déranger quelqu'un pour défaire ce qu'on
     * vient de faire. <b>Réservée au demandeur, le bureau compris</b> : annuler n'est pas
     * refuser, et le journal distingue les deux.</p>
     */
    public Versement annulerVersement(String versementId) {
        Versement versement = versementRepository.findById(versementId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
        currentAccount.requireSelf(versement.getMembre() == null ? null : versement.getMembre().getId());

        if (versement.getStatut() != StatutVersement.en_attente) {
            // Déjà validée : l'argent a bougé, il n'y a plus rien à annuler.
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", versement.getStatut());
        }

        versement.setStatut(StatutVersement.annule);
        Versement saved = versementRepository.save(versement);
        notifier.publish(DataChangeType.PAYMENT_REFUSED,
                versement.getMembre() == null ? null : versement.getMembre().getId(), saved.getId());
        journal.record(ActionJournal.VERSEMENT_ANNULE, "versement", saved.getId(),
                versement.getMembre() == null ? null : versement.getMembre().getId(),
                versement.getMontant(), StatutVersement.en_attente.name(), StatutVersement.annule.name());
        return saved;
    }

    public Versement refuserVersement(String versementId, String motif) {
        exerciceService.requireExerciceEnCours();
        Versement versement = versementRepository.findById(versementId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));

        if (versement.getStatut() != StatutVersement.en_attente) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", versement.getStatut());
        }

        versement.setStatut(StatutVersement.refuse);
        // Le motif est montré au membre : un refus sans explication l'oblige à aller demander,
        // ce que l'application devait justement éviter (tâche T15).
        versement.setMotifRefus(motif);
        Versement saved = versementRepository.save(versement);

        evenements.demandeRefusee(versement.getMembre(), versement.getRaison().name(),
                versement.getMontant(), motif);
        // Evenement precis pour les ecrans ouverts (tache T12) : type, membre concerne et
        // identifiant de l'operation, sans aucune donnee personnelle ni montant.
        notifier.publish(DataChangeType.PAYMENT_REFUSED,
                versement.getMembre() == null ? null : versement.getMembre().getId(), saved.getId());
        // Journal des operations (tache T13) : qui a fait quoi, dans la transaction de l'operation.
        journal.record(ActionJournal.VERSEMENT_REFUSE, "versement", saved.getId(),
                versement.getMembre() == null ? null : versement.getMembre().getId(),
                versement.getMontant(), StatutVersement.en_attente.name(), StatutVersement.refuse.name());

        return saved;
    }
}
