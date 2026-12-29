package com.mutuelle.api.service;

import com.mutuelle.api.config.AppProperties;
import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.CreateMembreRequest;
import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.InvitationInscription;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.InvitationInscriptionRepository;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.security.CurrentAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Inscription par lien envoyé par courriel (tâche T18).
 *
 * <p>Le secrétaire général saisissait lui-même chaque membre : nom, prénom, adresse, téléphone. La
 * mutuelle vise environ deux cents membres. Outre le temps que cela prend, <b>c'est lui qui se
 * trompe sur les données de quelqu'un d'autre</b>, et c'est le membre qui en subit les
 * conséquences — une adresse mal recopiée, et plus aucun courriel n'arrive, ce qui ferme du même
 * coup la vérification d'adresse, le mot de passe oublié et les reçus d'opération.</p>
 *
 * <p>Il envoie désormais un lien à une ou plusieurs adresses ; chacun remplit sa propre fiche ; il
 * n'a plus qu'à valider. <b>Valider reste indispensable</b> : sans cela, n'importe qui recevant un
 * lien transféré entrerait dans la mutuelle.</p>
 */
@Service
@Transactional
public class InvitationService {

    private static final Logger log = LoggerFactory.getLogger(InvitationService.class);

    /** Durée de validité d'un lien d'invitation. */
    public static final Duration VALIDITE = Duration.ofDays(7);

    /** Adresses invitées en une fois. Au-delà, c'est une liste à relire, pas une invitation. */
    public static final int MAX_PAR_ENVOI = 50;

    private final InvitationInscriptionRepository invitations;
    private final MembreRepository membres;
    private final MembreService membreService;
    private final MailService mails;
    private final NotificationEvents evenements;
    private final AuditService journal;
    private final CurrentAccount currentAccount;
    private final AppProperties properties;

    public InvitationService(InvitationInscriptionRepository invitations, MembreRepository membres,
                             MembreService membreService, MailService mails,
                             NotificationEvents evenements, AuditService journal,
                             CurrentAccount currentAccount, AppProperties properties) {
        this.invitations = invitations;
        this.membres = membres;
        this.membreService = membreService;
        this.mails = mails;
        this.evenements = evenements;
        this.journal = journal;
        this.currentAccount = currentAccount;
        this.properties = properties;
    }

    /**
     * Invite une ou plusieurs adresses.
     *
     * <p>Une adresse déjà membre est ignorée, et une invitation déjà en cours est <b>remplacée</b>
     * : réinviter quelqu'un doit renvoyer un lien utilisable, pas en créer un second qui ouvrirait
     * une deuxième fiche pour la même personne.</p>
     *
     * @return pour chaque adresse, ce qui en a été fait : {@code invitee}, {@code deja_membre},
     *         {@code courriel_non_parti}
     */
    public Map<String, String> inviter(List<String> courriels) {
        if (courriels == null || courriels.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED);
        }
        if (courriels.size() > MAX_PAR_ENVOI) {
            throw new BusinessException(ErrorCode.TOO_MANY_INVITATIONS, "max", MAX_PAR_ENVOI);
        }

        Map<String, String> resultat = new LinkedHashMap<>();
        for (String brut : courriels) {
            String courriel = brut == null ? "" : brut.trim();
            if (courriel.isEmpty() || resultat.containsKey(courriel)) {
                continue;
            }
            if (membres.findByCouriel(courriel).isPresent()) {
                resultat.put(courriel, "deja_membre");
                continue;
            }
            resultat.put(courriel, envoyerUneInvitation(courriel) ? "invitee" : "courriel_non_parti");
        }
        return resultat;
    }

    private boolean envoyerUneInvitation(String courriel) {
        InvitationInscription invitation = invitations
                .findByCourrielIgnoreCaseAndStatutIn(courriel,
                        List.of(InvitationInscription.Statut.ENVOYEE, InvitationInscription.Statut.REMPLIE))
                .orElseGet(() -> InvitationInscription.builder().courriel(courriel).build());

        String jeton = JetonDeLien.nouveau();
        invitation.setEmpreinte(JetonDeLien.empreinte(jeton));
        invitation.setStatut(InvitationInscription.Statut.ENVOYEE);
        invitation.setDateFin(LocalDateTime.now().plus(VALIDITE));
        invitation.setInvitePar(currentAccount.subject().orElse(null));
        InvitationInscription enregistree = invitations.save(invitation);

        journal.record(ActionJournal.MEMBRE_INVITE, "invitation", enregistree.getId(), null);

        // Le seul autre courriel qui parte vers une adresse non confirmée, et par nécessité :
        // c'est précisément l'adresse de quelqu'un qui n'est pas encore membre. Le garde-fou
        // des destinataires autorisés (tâche T9) reste la protection pendant les essais.
        boolean parti = MailTextes.invitationInscription(mails, courriel, lien(jeton), VALIDITE.toDays());
        if (!parti) {
            log.warn("[INVITATION] Lien non parti vers {}", courriel);
        }
        return parti;
    }

    /** L'invitation que ce lien désigne, si elle attend encore d'être remplie. */
    @Transactional(readOnly = true)
    public Optional<InvitationInscription> aRemplir(String jeton) {
        return invitations.findByEmpreinte(JetonDeLien.empreinte(jeton))
                .filter(invitation -> invitation.getStatut() == InvitationInscription.Statut.ENVOYEE)
                .filter(invitation -> invitation.getDateFin().isAfter(LocalDateTime.now()));
    }

    /**
     * La personne remplit sa fiche. Le lien n'est pas consommé pour autant : il reste la seule
     * façon de corriger une faute de frappe avant la validation du secrétaire général.
     */
    public InvitationInscription remplir(String jeton, String nom, String prenom, String telephone) {
        InvitationInscription invitation = aRemplir(jeton)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_USABLE));

        invitation.setNom(nom == null ? null : nom.trim());
        invitation.setPrenom(prenom == null ? null : prenom.trim());
        invitation.setTelephone(telephone == null ? null : telephone.trim());
        invitation.setStatut(InvitationInscription.Statut.REMPLIE);
        invitation.setDateRemplissage(LocalDateTime.now());
        InvitationInscription enregistree = invitations.save(invitation);

        // L'acteur est ici « le système » : la personne n'a pas de compte, c'est tout le sujet.
        journal.record(ActionJournal.INVITATION_REMPLIE, "invitation", enregistree.getId(), null);
        evenements.inscriptionAValider(nomComplet(enregistree));
        log.info("[INVITATION] Fiche remplie pour {}", enregistree.getCourriel());
        return enregistree;
    }

    /**
     * Le secrétaire général valide : le compte du membre est créé à partir de la fiche remplie.
     *
     * <p>C'est l'étape qui ne peut pas être supprimée : un lien transféré à quelqu'un d'autre ne
     * doit pas suffire à entrer dans la mutuelle.</p>
     */
    public Membre valider(String id) {
        InvitationInscription invitation = invitations.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_FOUND));
        if (invitation.getStatut() != InvitationInscription.Statut.REMPLIE) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", invitation.getStatut());
        }

        Membre membre = membreService.enregistrerMembre(CreateMembreRequest.builder()
                .nom(invitation.getNom())
                .prenom(invitation.getPrenom())
                .couriel(invitation.getCourriel())
                .telephone(invitation.getTelephone())
                .build());

        invitation.setStatut(InvitationInscription.Statut.VALIDEE);
        invitation.setDateDecision(LocalDateTime.now());
        invitation.setMembreId(membre.getId());
        invitations.save(invitation);

        journal.record(ActionJournal.INVITATION_VALIDEE, "invitation", invitation.getId(), membre.getId());
        log.info("[INVITATION] {} validee : membre {} cree", invitation.getCourriel(), membre.getId());
        return membre;
    }

    /** Le secrétaire général refuse, avec un motif — comme tout refus depuis la tâche T15. */
    public InvitationInscription refuser(String id, String motif) {
        InvitationInscription invitation = invitations.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_FOUND));
        if (invitation.getStatut() == InvitationInscription.Statut.VALIDEE) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "status", invitation.getStatut());
        }

        invitation.setStatut(InvitationInscription.Statut.REFUSEE);
        invitation.setMotifRefus(motif);
        invitation.setDateDecision(LocalDateTime.now());
        InvitationInscription enregistree = invitations.save(invitation);

        journal.record(ActionJournal.INVITATION_REFUSEE, "invitation", enregistree.getId(), null);
        return enregistree;
    }

    /** Adresse complète du lien, telle qu'elle part dans le courriel. */
    private String lien(String jeton) {
        String base = properties.publicUrl();
        if (base == null || base.isBlank()) {
            base = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        }
        return base.replaceAll("/+$", "") + Routes.INSCRIPTION + "/" + jeton;
    }

    private static String nomComplet(InvitationInscription invitation) {
        List<String> morceaux = new ArrayList<>();
        if (invitation.getNom() != null && !invitation.getNom().isBlank()) {
            morceaux.add(invitation.getNom().trim());
        }
        if (invitation.getPrenom() != null && !invitation.getPrenom().isBlank()) {
            morceaux.add(invitation.getPrenom().trim());
        }
        return morceaux.isEmpty() ? invitation.getCourriel() : String.join(" ", morceaux);
    }

    /** La langue de la page d'inscription : celle que le navigateur annonce, à défaut le français. */
    public static Locale langueDe(Locale demandee) {
        return demandee != null && "en".equals(demandee.getLanguage()) ? Locale.ENGLISH : Locale.FRENCH;
    }
}
