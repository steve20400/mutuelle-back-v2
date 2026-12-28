package com.mutuelle.api.service;

import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.ActionSecurite;
import com.mutuelle.api.entity.LigneJournal;
import com.mutuelle.api.entity.LigneJournalSecurite;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.repository.LigneJournalRepository;
import com.mutuelle.api.repository.LigneJournalSecuriteRepository;
import com.mutuelle.api.security.CurrentAccount;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Écrit les journaux (tâche T13).
 *
 * <p>Deux journaux, et la séparation est le cœur de la tâche. Le <b>journal des opérations</b>
 * enregistre les actes du bureau et les demandes des membres ; il est lu par le président et le
 * commissaire aux comptes, qui n'avaient jusqu'ici aucun moyen de contrôler le bureau autrement
 * qu'en croyant sur parole. Le <b>journal de sécurité</b> enregistre ce qui ne concerne que le
 * titulaire d'un compte — ses connexions, ses changements de mot de passe — et lui seul le voit :
 * ces lignes-là ne regardent pas le bureau, et les mélanger lui donnerait une vue sur la vie
 * privée des comptes sans rapport avec le contrôle des finances.</p>
 *
 * <p><b>Aucune valeur secrète n'est jamais écrite</b> : ni mot de passe, ni code secret, ni code
 * à usage unique, ni jeton. Les journaux disent qu'un mot de passe a changé, jamais lequel. Rien
 * dans la signature de ces méthodes ne permet d'ailleurs d'en passer une.</p>
 *
 * <p><b>Dans la transaction de l'opération.</b> Aucune annotation de transaction ici : le service
 * rejoint celle de l'appelant. Si l'opération échoue, la ligne n'est pas écrite ; si elle
 * réussit, la ligne l'est. C'est ce qui empêche un journal de raconter une histoire différente de
 * celle de la base.</p>
 *
 * <p><b>Un défaut du journal ne doit pas faire échouer l'opération.</b> Les erreurs sont
 * rattrapées et consignées dans les journaux du serveur : refuser le versement d'un membre parce
 * qu'une ligne d'historique n'a pas pu s'écrire serait une mauvaise affaire. La contrepartie est
 * assumée et écrite ici pour qu'elle ne surprenne personne.</p>
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    /** Longueur maximale conservée pour la description du téléphone. */
    private static final int APPAREIL_MAX = 200;

    private final LigneJournalRepository journal;
    private final LigneJournalSecuriteRepository journalSecurite;
    private final CurrentAccount currentAccount;

    public AuditService(LigneJournalRepository journal, LigneJournalSecuriteRepository journalSecurite,
                        CurrentAccount currentAccount) {
        this.journal = journal;
        this.journalSecurite = journalSecurite;
        this.currentAccount = currentAccount;
    }

    /** Une ligne au journal des opérations, sans montant ni changement d'état. */
    public void record(ActionJournal action, String typeCible, String cibleId, String membreId) {
        record(action, typeCible, cibleId, membreId, null, null, null, Map.of());
    }

    /** Une ligne avec le montant en jeu. */
    public void record(ActionJournal action, String typeCible, String cibleId, String membreId,
                       BigDecimal montant) {
        record(action, typeCible, cibleId, membreId, montant, null, null, Map.of());
    }

    /** Une ligne avec le montant et le changement d'état de l'opération. */
    public void record(ActionJournal action, String typeCible, String cibleId, String membreId,
                       BigDecimal montant, String statutAvant, String statutApres) {
        record(action, typeCible, cibleId, membreId, montant, statutAvant, statutApres, Map.of());
    }

    /**
     * Une ligne complète.
     *
     * @param details ce que l'action a de particulier — l'ancienne et la nouvelle valeur d'un
     *                paramètre, par exemple. <b>Jamais de valeur secrète.</b>
     */
    public void record(ActionJournal action, String typeCible, String cibleId, String membreId,
                       BigDecimal montant, String statutAvant, String statutApres,
                       Map<String, Object> details) {
        try {
            HttpServletRequest requete = requeteCourante().orElse(null);
            journal.save(LigneJournal.builder()
                    .typeActeur(typeActeur())
                    .acteurId(currentAccount.subject().orElse(null))
                    .roleActeur(roleActeur())
                    .action(action)
                    .typeCible(typeCible)
                    .cibleId(cibleId)
                    .membreId(membreId)
                    .montant(montant)
                    .statutAvant(statutAvant)
                    .statutApres(statutApres)
                    .details(details == null ? new HashMap<>() : new HashMap<>(details))
                    .adresseIp(requete == null ? null : requete.getRemoteAddr())
                    .appareil(appareil(requete))
                    .build());
        } catch (RuntimeException e) {
            // Voir la description de la classe : une ligne d'historique qui ne s'écrit pas ne
            // doit pas faire échouer l'opération d'un membre.
            log.error("[JOURNAL] Ligne {} non ecrite pour la cible {}", action, cibleId, e);
        }
    }

    /**
     * Une ligne au journal de sécurité, pour un compte donné.
     *
     * <p>Appelée aussi hors d'une demande authentifiée — un mot de passe faux à la connexion, par
     * exemple — d'où le compte passé en paramètre plutôt que lu dans le jeton.</p>
     */
    public void recordSecurity(TypeCompte typeCompte, String compteId, ActionSecurite action) {
        if (typeCompte == null || compteId == null) {
            return;
        }
        try {
            HttpServletRequest requete = requeteCourante().orElse(null);
            journalSecurite.save(LigneJournalSecurite.builder()
                    .typeCompte(typeCompte)
                    .compteId(compteId)
                    .action(action)
                    .adresseIp(requete == null ? null : requete.getRemoteAddr())
                    .appareil(appareil(requete))
                    .build());
        } catch (RuntimeException e) {
            log.error("[JOURNAL] Ligne de securite {} non ecrite pour le compte {}", action, compteId, e);
        }
    }

    /** MEMBRE, POSTE, ou SYSTEME quand le serveur agit de lui-même (rappels, échéances). */
    private String typeActeur() {
        if (!currentAccount.isAuthenticated()) {
            return "SYSTEME";
        }
        return currentAccount.isMember() ? "MEMBRE" : "POSTE";
    }

    /**
     * Intitulé du poste au moment de l'action, recopié dans la ligne : un poste change de
     * titulaire d'un exercice à l'autre, et la ligne doit rester lisible telle qu'écrite.
     */
    private String roleActeur() {
        if (!currentAccount.isAuthenticated()) {
            return null;
        }
        return currentAccount.roles().stream().findFirst().orElse(null);
    }

    private static String appareil(HttpServletRequest requete) {
        if (requete == null) {
            return null;
        }
        String annonce = requete.getHeader("User-Agent");
        if (annonce == null || annonce.isBlank()) {
            return null;
        }
        return annonce.length() > APPAREIL_MAX ? annonce.substring(0, APPAREIL_MAX) : annonce;
    }

    /** Vide quand le code tourne hors d'une demande : le planificateur des rappels, par exemple. */
    private static Optional<HttpServletRequest> requeteCourante() {
        return Optional.ofNullable(RequestContextHolder.getRequestAttributes())
                .filter(ServletRequestAttributes.class::isInstance)
                .map(ServletRequestAttributes.class::cast)
                .map(ServletRequestAttributes::getRequest);
    }
}
