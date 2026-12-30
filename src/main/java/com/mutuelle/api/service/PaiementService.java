package com.mutuelle.api.service;

import com.mutuelle.api.config.AppProperties;
import com.mutuelle.api.config.MobileMoneyProperties;
import com.mutuelle.api.entity.*;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.*;
import com.mutuelle.api.security.CurrentAccount;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Conduit les paiements par Mobile Money (tâche T16).
 *
 * <p><b>Trois règles tiennent toute cette classe</b>, et chacune a été payée par une erreur
 * classique dans ce genre de logiciel :</p>
 *
 * <ol>
 *   <li>« Demande acceptée » n'est pas « payé ». Aucun état d'opération ne bouge tant que
 *       l'opérateur n'a pas confirmé.</li>
 *   <li>La référence est dérivée de l'opération. Rejouer une demande ne crée donc jamais un
 *       second paiement chez l'opérateur, et le membre n'est pas débité deux fois.</li>
 *   <li>Un rappel n'est jamais cru sur parole : il dit seulement qu'il faut regarder maintenant.
 *       La décision se prend sur une interrogation de l'opérateur.</li>
 * </ol>
 *
 * <p>Ce service <b>ne valide pas l'opération</b> à la place du trésorier. Un paiement abouti est
 * enregistré et porté au journal ; le trésorier garde la main, notamment pour refuser un montant
 * inattendu. C'est volontaire : la confirmation de l'opérateur remplace le constat de l'arrivée de
 * la somme, pas la décision.</p>
 */
@Service
@Slf4j
public class PaiementService {

    private static final SecureRandom ALEA = new SecureRandom();

    /** Un numéro camerounais : neuf chiffres, éventuellement précédés de l'indicatif. */
    private static final java.util.regex.Pattern NUMERO =
            java.util.regex.Pattern.compile("^(?:\\+?237)?6\\d{8}$");

    private final PaiementOperateurRepository paiements;
    private final VersementRepository versements;
    private final SortieRepository sorties;
    private final RemboursementRepository remboursements;
    private final List<PasserellePaiement> passerelles;
    private final MobileMoneyProperties reglages;
    private final AppProperties app;
    private final CurrentAccount currentAccount;
    private final AuditService journal;

    public PaiementService(PaiementOperateurRepository paiements,
                           VersementRepository versements,
                           SortieRepository sorties,
                           RemboursementRepository remboursements,
                           List<PasserellePaiement> passerelles,
                           MobileMoneyProperties reglages,
                           AppProperties app,
                           CurrentAccount currentAccount,
                           AuditService journal) {
        this.paiements = paiements;
        this.versements = versements;
        this.sorties = sorties;
        this.remboursements = remboursements;
        this.passerelles = passerelles;
        this.reglages = reglages;
        this.app = app;
        this.currentAccount = currentAccount;
        this.journal = journal;
    }

    /**
     * Demande à l'opérateur de prélever la somme d'une opération déjà enregistrée.
     *
     * <p>L'opération doit exister, porter le moyen « Mobile Money » (tâche T19) et appartenir au
     * demandeur. On ne crée jamais l'opération ici : un paiement sans opération ne se rattacherait
     * à rien, et personne ne saurait à quoi le membre destinait son argent.</p>
     */
    @Transactional
    public PaiementOperateur demander(TypeOperation type, String operationId, Operateur operateur, String numero) {
        Operation operation = lire(type, operationId);
        currentAccount.requireSelfOrBoard(operation.membreId());

        if (operation.moyen() != MoyenPaiement.MOBILE_MONEY) {
            throw new BusinessException(ErrorCode.PAYMENT_NOT_MOBILE_MONEY);
        }
        String msisdn = normaliser(numero);
        if (msisdn == null) {
            throw new BusinessException(ErrorCode.PAYMENT_PHONE_INVALID);
        }
        limiterLesDemandes(operation.membreId());

        String reference = PaiementOperateur.referenceDe(type, operationId);
        // Idempotence : la meme operation porte toujours la meme reference. Si un paiement existe
        // deja et n'a pas echoue, on refuse d'en lancer un second — c'est ce qui empeche de
        // debiter deux fois le membre quand l'application renvoie la demande.
        Optional<PaiementOperateur> deja = paiements.findByReference(reference);
        if (deja.isPresent()) {
            PaiementOperateur existant = deja.get();
            if (existant.getEtat() == EtatPaiement.ABOUTI || existant.enAttente()) {
                throw new BusinessException(ErrorCode.PAYMENT_ALREADY_RUNNING,
                        "etat", existant.getEtat().name());
            }
            // Echoue ou expire : on reprend la meme ligne, donc la meme reference.
            paiements.delete(existant);
            paiements.flush();
        }

        String jetonClair = jetonDeRappel();
        PaiementOperateur paiement = PaiementOperateur.builder()
                .reference(reference)
                .typeOperation(type)
                .operationId(operationId)
                .membreId(operation.membreId())
                .operateur(operateur)
                .montant(operation.montant())
                .numero(msisdn)
                .etat(EtatPaiement.DEMANDE)
                .jetonRappelEmpreinte(empreinte(jetonClair))
                .dateDemande(LocalDateTime.now())
                .build();

        PasserellePaiement passerelle = passerellePour(operateur);
        PasserellePaiement.Reponse reponse = passerelle.demander(paiement, adresseDeRappel(operateur, jetonClair));
        paiement.setDerniereReponse(reponse.detail());

        if (!reponse.acceptee()) {
            // L'operateur a refuse, ou n'a pas repondu. Dans les deux cas rien n'est preleve ; on
            // garde la trace pour que le membre sache pourquoi, et il peut recommencer.
            paiement.setEtat(reponse.etat() == null ? EtatPaiement.ECHOUE : reponse.etat());
            paiement.setDateResultat(LocalDateTime.now());
            PaiementOperateur refuse = paiements.save(paiement);
            journal.record(ActionJournal.PAIEMENT_ECHOUE, "paiement", refuse.getId(),
                    refuse.getMembreId(), refuse.getMontant(), null, refuse.getEtat().name(),
                    Map.of("operateur", operateur.name()));
            throw new BusinessException(ErrorCode.PAYMENT_REFUSED, "operateur", operateur.nom());
        }

        PaiementOperateur enregistre = paiements.save(paiement);
        journal.record(ActionJournal.PAIEMENT_DEMANDE, "paiement", enregistre.getId(),
                enregistre.getMembreId(), enregistre.getMontant(), null, EtatPaiement.DEMANDE.name(),
                Map.of("operateur", operateur.name(), "operation", type.name() + ' ' + operationId));
        return enregistre;
    }

    /** Où en est ce paiement, d'après l'opérateur lui-même. */
    @Transactional
    public PaiementOperateur rafraichir(String reference) {
        PaiementOperateur paiement = paiements.findByReference(reference)
                .orElseThrow(() -> new BusinessException(ErrorCode.OPERATOR_PAYMENT_NOT_FOUND));
        currentAccount.requireSelfOrBoard(paiement.getMembreId());
        return interroger(paiement);
    }

    /**
     * Donne suite à un rappel de l'opérateur.
     *
     * <p>Le rappel ne porte <b>aucune décision</b> : il dit seulement qu'il faut regarder
     * maintenant. L'adresse de rappel étant publique, n'importe qui peut y annoncer « paiement
     * abouti » ; le jeton montre que l'appel vient de l'opérateur, et l'interrogation qui suit
     * est ce qui tranche.</p>
     */
    @Transactional
    public void rappel(String jetonClair) {
        Optional<PaiementOperateur> trouve = paiements.findByJetonRappelEmpreinte(empreinte(jetonClair));
        if (trouve.isEmpty()) {
            log.warn("[PAIEMENT] Rappel recu avec un jeton inconnu : ignore");
            journal.record(ActionJournal.PAIEMENT_RAPPEL_REFUSE, "paiement", null, null);
            return;
        }
        interroger(trouve.get());
    }

    /**
     * Reprend les paiements restés sans réponse.
     *
     * <p><b>C'est le mécanisme principal, et non un filet de secours</b> : notre hébergeur arrête
     * le serveur après un quart d'heure sans visite, et un rappel reçu pendant son sommeil est
     * perdu. Le rappel ne fait que gagner quelques secondes.</p>
     */
    @Scheduled(fixedDelay = 120_000, initialDelay = 60_000)
    @Transactional
    public void reprendreLesPaiementsEnAttente() {
        List<PaiementOperateur> enAttente = paiements.findByEtatOrderByDateDemandeAsc(EtatPaiement.DEMANDE);
        if (enAttente.isEmpty()) {
            return;
        }
        LocalDateTime limite = LocalDateTime.now().minus(reglages.delaiExpiration());
        for (PaiementOperateur paiement : enAttente) {
            if (paiement.getDateDemande().isBefore(limite)) {
                // Expire : l'argent n'a peut-etre jamais quitte le compte du membre, mais nous
                // n'en savons rien. On ne credite rien, et on ne declare pas un refus.
                paiement.setEtat(EtatPaiement.EXPIRE);
                paiement.setDateResultat(LocalDateTime.now());
                paiements.save(paiement);
                journal.record(ActionJournal.PAIEMENT_EXPIRE, "paiement", paiement.getId(),
                        paiement.getMembreId(), paiement.getMontant(),
                        EtatPaiement.DEMANDE.name(), EtatPaiement.EXPIRE.name());
                log.info("[PAIEMENT] Reference {} expiree sans reponse de {}", paiement.getReference(),
                        paiement.getOperateur().nom());
                continue;
            }
            interroger(paiement);
        }
    }

    /** Les paiements d'une opération, du plus récent au plus ancien. */
    public List<PaiementOperateur> historique(TypeOperation type, String operationId) {
        Operation operation = lire(type, operationId);
        currentAccount.requireSelfOrBoard(operation.membreId());
        return paiements.findByTypeOperationAndOperationIdOrderByDateDemandeDesc(type, operationId);
    }

    // --- Interne --------------------------------------------------------------

    private PaiementOperateur interroger(PaiementOperateur paiement) {
        if (!paiement.enAttente()) {
            return paiement;
        }
        PasserellePaiement.Reponse reponse = passerellePour(paiement.getOperateur()).interroger(paiement);
        paiement.setDateDerniereInterrogation(LocalDateTime.now());
        if (reponse.detail() != null && !reponse.detail().isBlank()) {
            paiement.setDerniereReponse(reponse.detail());
        }
        // Un operateur injoignable ne tranche rien : l'etat ne bouge pas.
        if (reponse.etat() == null || reponse.etat() == EtatPaiement.DEMANDE) {
            return paiements.save(paiement);
        }

        EtatPaiement avant = paiement.getEtat();
        paiement.setEtat(reponse.etat());
        paiement.setDateResultat(LocalDateTime.now());
        PaiementOperateur enregistre = paiements.save(paiement);
        journal.record(reponse.etat() == EtatPaiement.ABOUTI
                        ? ActionJournal.PAIEMENT_ABOUTI : ActionJournal.PAIEMENT_ECHOUE,
                "paiement", enregistre.getId(), enregistre.getMembreId(), enregistre.getMontant(),
                avant.name(), reponse.etat().name(),
                Map.of("operateur", enregistre.getOperateur().name()));
        log.info("[PAIEMENT] Reference {} : {} — {}", enregistre.getReference(), reponse.etat(),
                enregistre.getOperateur().nom());
        return enregistre;
    }

    private PasserellePaiement passerellePour(Operateur operateur) {
        return passerelles.stream()
                .filter(p -> p.operateur() == operateur)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Aucune passerelle pour " + operateur));
    }

    /**
     * Adresse que l'opérateur appellera, jeton compris.
     *
     * <p>Sans adresse publique déclarée, on n'en envoie aucune : une adresse relative ne mène
     * nulle part depuis Internet. La reprise par interrogation suffit alors — elle est de toute
     * façon le mécanisme principal.</p>
     */
    private String adresseDeRappel(Operateur operateur, String jetonClair) {
        String racine = app.publicUrl();
        if (racine == null || racine.isBlank()) {
            return null;
        }
        String suffixe = operateur == Operateur.MTN_MOMO ? "mtn" : "orange";
        return racine.replaceAll("/+$", "") + "/api/paiements/rappel/" + suffixe + '/' + jetonClair;
    }

    /** Chaque demande fait sonner le téléphone du membre : une boucle le rendrait inutilisable. */
    private void limiterLesDemandes(String membreId) {
        long recentes = paiements.countByMembreIdAndDateDemandeAfter(membreId, LocalDateTime.now().minusHours(1));
        if (recentes >= reglages.maxDemandesParHeure()) {
            throw new BusinessException(ErrorCode.PAYMENT_TOO_MANY_REQUESTS,
                    "limite", reglages.maxDemandesParHeure());
        }
    }

    /** Numéro au format attendu par les opérateurs : neuf chiffres, sans indicatif ni espaces. */
    private static String normaliser(String numero) {
        if (numero == null) {
            return null;
        }
        String propre = numero.replaceAll("[\\s.-]", "");
        if (!NUMERO.matcher(propre).matches()) {
            return null;
        }
        return propre.startsWith("+237") ? propre.substring(4)
                : propre.startsWith("237") ? propre.substring(3) : propre;
    }

    private static String jetonDeRappel() {
        byte[] octets = new byte[32];
        ALEA.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    private static String empreinte(String jetonClair) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest(jetonClair.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception impossible) {
            throw new IllegalStateException("SHA-256 absent de la machine virtuelle", impossible);
        }
    }

    /** Ce que les trois types d'opération ont en commun, vu d'ici. */
    private record Operation(String membreId, BigDecimal montant, MoyenPaiement moyen) {
    }

    private Operation lire(TypeOperation type, String operationId) {
        return switch (type) {
            case VERSEMENT -> versements.findById(operationId)
                    .map(v -> new Operation(v.getMembre() == null ? null : v.getMembre().getId(),
                            v.getMontant(), v.getMoyenPaiement()))
                    .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
            case SORTIE -> sorties.findById(operationId)
                    .map(s -> new Operation(s.getMembre() == null ? null : s.getMembre().getId(),
                            s.getMontant(), s.getMoyenPaiement()))
                    .orElseThrow(() -> new BusinessException(ErrorCode.DISBURSEMENT_NOT_FOUND));
            case REMBOURSEMENT -> remboursements.findById(operationId)
                    .map(r -> new Operation(membreDuRemboursement(r), r.getMontant(), r.getMoyenPaiement()))
                    .orElseThrow(() -> new BusinessException(ErrorCode.REPAYMENT_NOT_FOUND));
        };
    }

    private static String membreDuRemboursement(Remboursement remboursement) {
        if (remboursement.getPret() == null || remboursement.getPret().getMembre() == null) {
            return null;
        }
        return remboursement.getPret().getMembre().getId();
    }
}
