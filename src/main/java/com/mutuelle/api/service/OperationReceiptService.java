package com.mutuelle.api.service;

import com.mutuelle.api.config.AppProperties;
import com.mutuelle.api.config.Routes;
import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.RecuOperation;
import com.mutuelle.api.entity.Remboursement;
import com.mutuelle.api.entity.Sortie;
import com.mutuelle.api.entity.StatutSortie;
import com.mutuelle.api.entity.StatutVersement;
import com.mutuelle.api.entity.TypeOperation;
import com.mutuelle.api.entity.Versement;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.RecuOperationRepository;
import com.mutuelle.api.repository.RemboursementRepository;
import com.mutuelle.api.repository.SortieRepository;
import com.mutuelle.api.repository.VersementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Reçu envoyé après chaque opération, et lien « Ce n'est pas moi » (tâche T11).
 *
 * <p>Le code secret et le code reçu par courriel protègent <i>avant</i> l'opération. Le reçu
 * protège <i>après</i> : il est le seul moyen qu'a le titulaire d'apprendre qu'une opération
 * est passée sur son compte sans lui. Les deux vont ensemble — une protection qu'on ne peut pas
 * constater ne sert qu'à ceux qui la contournent.</p>
 *
 * <p><b>Ce que le lien fait dépend de l'état de l'opération</b>, et c'est tout son intérêt ici :
 * le trésorier valide, donc une demande est presque toujours encore en attente, et le lien
 * l'<b>annule avant que l'argent ne bouge</b>. Si elle est déjà exécutée, il <b>bloque le
 * compte</b> et prévient le trésorier et le président, qui traitent l'incident à la main. Il ne
 * promet jamais un remboursement : la mutuelle ne peut pas rendre un argent déjà sorti de la
 * caisse, et le lui faire croire serait pire que de ne rien dire.</p>
 *
 * <p>Le lien vaut vingt-quatre heures et ne sert qu'une fois.</p>
 */
@Service
@Transactional
public class OperationReceiptService {

    private static final Logger log = LoggerFactory.getLogger(OperationReceiptService.class);

    /** Durée de validité du lien. */
    public static final Duration VALIDITE = Duration.ofHours(24);

    /** Chemin de la page, hors de /api : c'est une page web ouverte depuis un courriel. */
    public static final String CHEMIN = Routes.NOT_ME;

    private static final SecureRandom ALEA = new SecureRandom();

    /** Ce que la page doit afficher. */
    public enum Resultat {
        /** Lien inconnu, périmé, ou déjà suivi. */
        LIEN_INCONNU,
        /** Lien valable : la page demande confirmation avant d'agir. */
        A_CONFIRMER,
        /** L'opération était encore en attente : elle vient d'être annulée. */
        ANNULEE,
        /** L'opération était déjà exécutée : le compte est bloqué, le bureau prévenu. */
        COMPTE_BLOQUE
    }

    private final RecuOperationRepository recus;
    private final MembreRepository membres;
    private final VersementRepository versements;
    private final SortieRepository sorties;
    private final RemboursementRepository remboursements;
    private final MailService mails;
    private final Messages messages;
    private final NotificationEvents evenements;
    private final AuditService journal;
    private final AppProperties properties;

    public OperationReceiptService(RecuOperationRepository recus, MembreRepository membres,
                                   VersementRepository versements, SortieRepository sorties,
                                   RemboursementRepository remboursements, MailService mails,
                                   Messages messages, NotificationEvents evenements,
                                   AuditService journal, AppProperties properties) {
        this.recus = recus;
        this.membres = membres;
        this.versements = versements;
        this.sorties = sorties;
        this.remboursements = remboursements;
        this.mails = mails;
        this.messages = messages;
        this.evenements = evenements;
        this.journal = journal;
        this.properties = properties;
    }

    /**
     * Enregistre le reçu de l'opération et l'envoie au membre, avec son lien de contestation.
     *
     * <p>L'envoi du courriel ne peut pas faire échouer l'opération que la personne vient de
     * demander : son échec reste dans les journaux. L'enregistrement du reçu, lui, n'est pas
     * rattrapé — il se fait dans la transaction de l'opération, et une erreur à cet endroit est
     * un défaut qu'il faut voir, pas un incident à taire. Le rattraper ne servirait d'ailleurs à
     * rien : la transaction serait déjà condamnée, et l'opération échouerait à la validation.</p>
     *
     * @param operation nom court de l'opération : {@code epargne}, {@code retrait}, {@code pret}…
     */
    public void emettre(Membre membre, TypeOperation type, String operationId,
                        BigDecimal montant, String operation) {
        if (membre == null || operationId == null) {
            return;
        }
        String jeton = nouveauJeton();
        recus.save(RecuOperation.builder()
                .typeOperation(type)
                .operationId(operationId)
                .membre(membre)
                .montant(montant == null ? BigDecimal.ZERO : montant)
                .libelle(operation)
                .empreinte(empreinte(jeton))
                .dateFin(LocalDateTime.now().plus(VALIDITE))
                .build());

        // Rien ne part vers une adresse non confirmée (tâche T9). Le reçu existe quand même :
        // il porte le lien, que le bureau peut retrouver, et servira au registre (tâche T13).
        if (!Boolean.TRUE.equals(membre.getCourrielVerifie())) {
            log.debug("[RECU] Membre {} sans adresse confirmee : recu enregistre, courriel non envoye",
                    membre.getId());
            return;
        }
        try {
            Locale langue = Locale.forLanguageTag(
                    membre.getLanguePreferee() == null || membre.getLanguePreferee().isBlank()
                            ? "fr" : membre.getLanguePreferee());
            String libelle = messages.text("operation." + operation, Map.of(), langue);
            if (!MailTextes.recuOperation(mails, membre, libelle, montant, lien(jeton))) {
                log.warn("[RECU] Recu non parti vers le membre {}", membre.getId());
            }
        } catch (RuntimeException e) {
            // Mise en page, modèle, adresse d'expédition : rien de tout cela ne touche la base,
            // et rien de tout cela ne justifie de refuser l'opération à la personne.
            log.error("[RECU] Courriel du recu non compose pour l'operation {}", operationId, e);
        }
    }

    /** Lit le reçu que ce lien désigne, sans rien changer : c'est l'affichage de la page. */
    @Transactional(readOnly = true)
    public Optional<RecuOperation> consulter(String jeton) {
        return recus.findByEmpreinte(empreinte(jeton))
                .filter(recu -> recu.getDateUtilisation() == null)
                .filter(recu -> recu.getDateFin().isAfter(LocalDateTime.now()));
    }

    /**
     * Suit le lien : annule l'opération si elle est encore en attente, bloque le compte si elle
     * est déjà exécutée. Le lien est consommé dans les deux cas.
     */
    public Resultat contester(String jeton) {
        Optional<RecuOperation> trouve = consulter(jeton);
        if (trouve.isEmpty()) {
            return Resultat.LIEN_INCONNU;
        }
        RecuOperation recu = trouve.get();
        boolean annulee = annulerSiEnAttente(recu);

        recu.setDateUtilisation(LocalDateTime.now());
        recu.setSuite(annulee ? RecuOperation.Suite.ANNULEE : RecuOperation.Suite.COMPTE_BLOQUE);
        recus.save(recu);

        if (annulee) {
            log.warn("[RECU] Operation {} {} annulee par son titulaire {}",
                    recu.getTypeOperation(), recu.getOperationId(), recu.getMembre().getId());
            evenements.operationContestee(recu.getMembre(), recu.getMontant(), false);
            journal.record(ActionJournal.OPERATION_CONTESTEE, recu.getTypeOperation().name().toLowerCase(),
                    recu.getOperationId(), recu.getMembre().getId(), recu.getMontant());
            return Resultat.ANNULEE;
        }

        bloquerLeCompte(recu);
        log.warn("[RECU] Operation {} {} contestee APRES execution : compte {} bloque",
                recu.getTypeOperation(), recu.getOperationId(), recu.getMembre().getId());
        evenements.operationContestee(recu.getMembre(), recu.getMontant(), true);
        journal.record(ActionJournal.OPERATION_CONTESTEE, recu.getTypeOperation().name().toLowerCase(),
                recu.getOperationId(), recu.getMembre().getId(), recu.getMontant());
        journal.record(ActionJournal.COMPTE_BLOQUE, "membre", recu.getMembre().getId(),
                recu.getMembre().getId());
        return Resultat.COMPTE_BLOQUE;
    }

    /**
     * Remet l'opération à l'état refusé si elle attendait encore une validation.
     *
     * <p>Les transitions sont écrites ici plutôt que confiées aux routes de refus du bureau :
     * ce n'est pas le même acte. Un refus vient du trésorier, après examen, et prévient le
     * membre que sa demande est rejetée ; ici, c'est le membre qui annule une demande qu'il n'a
     * pas faite. Les routes du bureau exigent d'ailleurs un exercice ouvert et un rôle, dont
     * cette page ne dispose pas — c'est le jeton du lien qui l'autorise.</p>
     *
     * @return vrai si l'opération a pu être annulée, faux si elle ne peut plus l'être — déjà
     *         validée, déjà refusée, ou introuvable. Dans le doute, on ne dit pas « annulé » :
     *         le compte est bloqué et le bureau prévenu, ce qui est le côté prudent.
     */
    private boolean annulerSiEnAttente(RecuOperation recu) {
        return switch (recu.getTypeOperation()) {
            case VERSEMENT -> versements.findById(recu.getOperationId())
                    .filter(v -> v.getStatut() == StatutVersement.en_attente)
                    .map(this::annuler)
                    .orElse(false);
            case SORTIE -> sorties.findById(recu.getOperationId())
                    .filter(s -> s.getStatut() == StatutSortie.en_attente_secretaire_general
                            || s.getStatut() == StatutSortie.en_attente_tresorier)
                    .map(this::annuler)
                    .orElse(false);
            case REMBOURSEMENT -> remboursements.findById(recu.getOperationId())
                    .filter(r -> "en_attente_tr".equals(r.getStatut()))
                    .map(this::annuler)
                    .orElse(false);
        };
    }

    private boolean annuler(Versement versement) {
        versement.setStatut(StatutVersement.refuse);
        versements.save(versement);
        return true;
    }

    private boolean annuler(Sortie sortie) {
        sortie.setStatut(StatutSortie.refuse_par_sg_refuse_par_tr);
        sorties.save(sortie);
        return true;
    }

    private boolean annuler(Remboursement remboursement) {
        remboursement.setStatut("refuse_tr");
        remboursements.save(remboursement);
        return true;
    }

    /**
     * Ferme le compte et coupe les sessions ouvertes. Le compte le reste jusqu'à ce que le
     * bureau ait traité l'incident : à la différence du verrouillage après mots de passe faux
     * (tâche T7), aucun délai ne le lève. Couper les sessions emploie le mécanisme de la tâche
     * T10 — sans cela, celui qui tient le téléphone resterait connecté.
     */
    private void bloquerLeCompte(RecuOperation recu) {
        Membre membre = recu.getMembre();
        membre.setCompteBloque(true);
        membre.setDateBlocage(LocalDateTime.now());
        membre.setRaisonBlocage("Operation contestee par le titulaire : " + recu.getTypeOperation()
                + " " + recu.getOperationId());
        membre.setVersionJeton((membre.getVersionJeton() == null ? 0 : membre.getVersionJeton()) + 1);
        membres.save(membre);
    }

    /** Adresse complète du lien, telle qu'elle part dans le courriel. */
    private String lien(String jeton) {
        String base = properties.publicUrl();
        if (base == null || base.isBlank()) {
            // Déduite de la demande en cours : suffisant en développement, faux derrière un
            // répartiteur, où le lien pointerait vers l'adresse interne du serveur.
            base = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        }
        return base.replaceAll("/+$", "") + CHEMIN + "/" + jeton;
    }

    /** 256 bits tirés au sort, en base 64 sans caractère à échapper dans une adresse. */
    private static String nouveauJeton() {
        byte[] octets = new byte[32];
        ALEA.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    /**
     * SHA-256 du jeton. Pas BCrypt, contrairement aux codes à six chiffres : BCrypt est lent
     * exprès, pour protéger un secret devinable — un million de possibilités pour six chiffres.
     * Un jeton de 256 bits tirés au sort n'est pas devinable ; le hachage n'a plus qu'à être
     * déterministe, pour que la ligne se retrouve par son empreinte.
     */
    private static String empreinte(String jeton) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha256.digest(jeton.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 est exigé de toute machine virtuelle Java : cette branche n'arrive pas.
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
