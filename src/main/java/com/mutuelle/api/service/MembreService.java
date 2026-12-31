package com.mutuelle.api.service;

import com.mutuelle.api.repository.PosteRepository;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.config.TemporaryPasswordProperties;
import com.mutuelle.api.entity.IntitulePoste;
import com.mutuelle.api.dto.CreateMembreRequest;
import com.mutuelle.api.dto.ReplenishmentShares;
import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.ActionSecurite;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.security.CurrentAccount;
import com.mutuelle.api.security.TransactionSecurity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class MembreService {

    private static final Logger log = LoggerFactory.getLogger(MembreService.class);

    /**
     * Mot de passe donné à tout compte créé par le secrétaire général, et affiché par
     * l'application mobile au moment de la création ({@code TEMPORARY_PASSWORD} de son
     * code source). Il est identique pour tout le monde : il ne vaut que le temps de la
     * première connexion.
     */
    public static final String MOT_DE_PASSE_PROVISOIRE = "MonMot2Passe!";

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private ExerciceService exerciceService;

    @Autowired
    private CurrentAccount currentAccount;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private PasswordChangeService passwordChangeService;

    @Autowired
    private PasswordPolicy passwordPolicy;

    @Autowired
    private TransactionSecurity transactionSecurity;

    @Autowired
    private AuditService journal;

    @Autowired
    private PosteRepository posteRepository;

    @Autowired
    private Messages messages;

    @Autowired
    private TemporaryPasswordProperties motDePasseProvisoire;

    public List<Membre> getAllMembres() {
        return membreRepository.findAll();
    }

    public Optional<Membre> getMembreById(String id) {
        return membreRepository.findById(id);
    }

    /**
     * Connexion d'un membre, avec le compteur de tentatives de la tâche T7.
     *
     * <p>Un compte verrouillé l'est <b>avant</b> toute comparaison : le bon mot de passe ne
     * rouvre pas un compte bloqué, sinon la protection serait sans effet. Un identifiant
     * inconnu renvoie simplement « vide », comme avant : on ne révèle pas si le compte
     * existe.</p>
     */
    public Optional<Membre> loginMembre(String email, String password) {
        Optional<Membre> membreOpt = membreRepository.findByCouriel(email);
        if (membreOpt.isEmpty()) {
            return Optional.empty();
        }
        Membre membre = membreOpt.get();
        // Compte bloqué après une opération contestée (tâche T11) : avant toute comparaison de
        // mot de passe, comme le verrouillage — le bon mot de passe ne rouvre pas un compte que
        // son titulaire a lui-même fait fermer.
        if (Boolean.TRUE.equals(membre.getCompteBloque())) {
            throw new BusinessException(ErrorCode.ACCOUNT_BLOCKED);
        }
        loginAttemptService.requireNotLocked(membre);
        if (!passwordService.matches(password, membre.getMotDePasse())) {
            BusinessException locked = loginAttemptService.recordFailure(membre);
            if (locked != null) {
                throw locked;
            }
            return Optional.empty();
        }
        loginAttemptService.recordSuccess(membre);
        // Journal de securite, visible du seul titulaire (tache T13) : ses connexions ne
        // regardent pas le bureau.
        journal.recordSecurity(TypeCompte.MEMBRE, membre.getId(), ActionSecurite.CONNEXION);
        return Optional.of(membre);
    }

    public Membre updateMembre(String id, Membre updated) {
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        
        // Changer l'adresse ou le téléphone, c'est déplacer l'endroit où arrivent les codes et
        // les avertissements : c'est le premier geste de qui prend la main sur un compte. D'où
        // le niveau sensible, et seulement quand la valeur change réellement (tâche T11).
        if (aChange(existing.getCouriel(), updated.getCouriel())
                || aChange(existing.getTelephone(), updated.getTelephone())) {
            transactionSecurity.requireSensitive();
        }

        existing.setNom(updated.getNom());
        existing.setPrenom(updated.getPrenom());
        existing.setCouriel(updated.getCouriel());
        existing.setTelephone(updated.getTelephone());
        existing.setPhoto(updated.getPhoto());
        
        if (updated.getMotDePasse() != null && !updated.getMotDePasse().trim().isEmpty()) {
            // Même chemin que les routes du mot de passe (tâche T10) : règles vérifiées,
            // sessions fermées, titulaire averti. L'enregistrement reste celui de cette
            // méthode, un peu plus bas, et il n'y en a qu'un.
            passwordChangeService.preparerNouveauMotDePasse(existing, updated.getMotDePasse());
        }
        
        return membreRepository.save(existing);
    }

    public Membre createMembre(Membre membre) {
        if (membre.getMotDePasse() == null || membre.getMotDePasse().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.PASSWORD_REQUIRED);
        }
        // Règles du mot de passe à la création aussi (tâche T10) : le nom du titulaire
        // n'est pas encore relu en base, seules la longueur et la banalité sont vérifiées.
        passwordPolicy.verifier(membre.getMotDePasse(), null);
        membre.setMotDePasse(passwordService.encode(membre.getMotDePasse()));

        if (membre.getDetteInscription() == null) {
            membre.setDetteInscription(java.math.BigDecimal.ZERO);
        }
        if (membre.getDetteSolidarite() == null) {
            membre.setDetteSolidarite(java.math.BigDecimal.ZERO);
        }
        if (membre.getSolidaritePayee() == null) {
            membre.setSolidaritePayee(false);
        }
        if (membre.getInscriptionPayee() == null) {
            membre.setInscriptionPayee(false);
        }

        return membreRepository.save(membre);
    }

    public Membre enregistrerMembre(CreateMembreRequest request) {
        if (membreRepository.findByCouriel(request.getCouriel()).isPresent()) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_USED, "email", request.getCouriel());
        }

        boolean isInscriptionPayee = request.getInscriptionPayee() != null ? request.getInscriptionPayee() : false;

        // Un membre créé pendant un exercice ouvert doit les mêmes parts que les membres
        // actifs à l'ouverture ; sans exercice, rien n'est dû avant la prochaine ouverture.
        // Les statuts découlent des dettes : un statut « non payé » avec 0 FCFA à payer
        // bloquait le membre devant un paiement impossible.
        BigDecimal registrationDebt = BigDecimal.ZERO;
        BigDecimal solidarityDebt = BigDecimal.ZERO;
        Optional<ReplenishmentShares> shares = exerciceService.sharesForNewMember();
        if (shares.isPresent()) {
            registrationDebt = isInscriptionPayee ? BigDecimal.ZERO : shares.get().registration();
            solidarityDebt = shares.get().solidarity();
        }

        Membre membre = Membre.builder()
                .nom(request.getNom())
                .prenom(request.getPrenom())
                .couriel(request.getCouriel())
                .telephone(request.getTelephone())
                .photo(request.getPhoto())
                .compteVerifie(false)
                .inscriptionPayee(registrationDebt.signum() == 0)
                .solidaritePayee(solidarityDebt.signum() == 0)
                .detteInscription(registrationDebt)
                .detteSolidarite(solidarityDebt)
                .build();

        // Mot de passe provisoire. Tire au sort quand le reglage est allume, commun sinon.
        //
        // Le mot de passe commun ne protege rien : il est le meme pour tout le monde et publie
        // dans le code de l'application mobile, qui l'affiche au secretaire general depuis sa
        // propre constante. C'est pour cela que le tirage au sort est livre ETEINT : l'allumer
        // avant que l'application ne lise le mot de passe de la reponse rendrait tout nouveau
        // compte inaccessible — le secretaire general transmettrait un mot de passe qui n'est
        // plus celui du compte.
        //
        // La reponse porte le mot de passe dans les DEUX cas : c'est ce qui permet a
        // l'application de passer a la reponse des maintenant, sous l'un ou l'autre reglage.
        String provisoire = motDePasseProvisoire.random()
                ? passwordChangeService.engendrerUnMotDePasseProvisoire(membre)
                : MOT_DE_PASSE_PROVISOIRE;
        membre.setMotDePasse(passwordService.encode(provisoire));
        membre.setDoitChangerMotDePasse(true);

        Membre saved = membreRepository.save(membre);

        // Le mot de passe n'est jamais écrit dans les journaux : il y resterait lisible par qui
        // accède à l'hébergement, alors qu'il ouvre un compte tant qu'il n'a pas été changé.
        log.info("[SG - Enregistrement Membre] Compte cree pour {} avec un mot de passe provisoire {}",
                request.getCouriel(), motDePasseProvisoire.random() ? "tire au sort" : "commun");
        // Journal des operations (tache T13).
        journal.record(ActionJournal.MEMBRE_CREE, "membre", saved.getId(), saved.getId());

        // Rendu une seule fois, sur cette réponse : c'est par là que le secrétaire général
        // l'apprend. Le champ est transitoire, donc rien n'en est conservé.
        saved.setMotDePasseProvisoire(provisoire);
        return saved;
    }

    /**
     * Enregistre la langue dans laquelle écrire à ce membre hors demande (tâche T2).
     * Un membre ne choisit que pour lui-même ; le bureau peut le faire pour un membre.
     */
    public Membre changerLangue(String id, String langue) {
        currentAccount.requireSelfOrBoard(id);
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        existing.setLanguePreferee(langue);
        return membreRepository.save(existing);
    }

    public Membre modifierMotDePasse(String id, String nouveauMotDePasse) {
        return modifierMotDePasse(id, nouveauMotDePasse, null);
    }

    public Membre modifierMotDePasse(String id, String nouveauMotDePasse, String ancienMotDePasse) {
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        if (nouveauMotDePasse == null || nouveauMotDePasse.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.PASSWORD_EMPTY);
        }

        // Compte déjà activé : l'ancien mot de passe est obligatoire
        if (Boolean.TRUE.equals(existing.getCompteVerifie())) {
            if (ancienMotDePasse == null || ancienMotDePasse.isBlank()
                    || !passwordService.matches(ancienMotDePasse, existing.getMotDePasse())) {
                throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
            }
        }

        // Les règles du mot de passe, la fermeture des sessions ouvertes sur les autres
        // téléphones et l'avertissement au titulaire : tâche T10.
        passwordChangeService.preparerNouveauMotDePasse(existing, nouveauMotDePasse);
        // Propre à cette route : c'est elle qui sert d'activation du compte.
        existing.setCompteVerifie(true);
        Membre enregistre = membreRepository.save(existing);
        // Journal des operations (tache T13).
        journal.record(ActionJournal.MEMBRE_MODIFIE, "membre", id, id);
        return enregistre;
    }

    /**
     * De quoi écrire au secrétaire général pour demander la réactivation de son compte (T20).
     *
     * <p>Pas de messagerie dans l'application : c'est un choix, et il tient au temps réel qu'elle
     * imposerait pour rien. Le téléphone ouvre son propre logiciel de courrier, avec un objet et
     * un texte déjà écrits — que la personne <b>modifie si elle veut</b>. Les textes viennent du
     * catalogue de messages comme tout le reste, pour qu'on les reformule sans toucher au
     * programme.</p>
     *
     * @return l'adresse du secrétaire général, l'objet et le corps du message
     */
    public Map<String, String> messageDeReactivation(String id) {
        currentAccount.requireSelfOrBoard(id);
        Membre membre = membreRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        Map<String, Object> valeurs = Map.of(
                "nom", (membre.getNom() == null ? "" : membre.getNom()).trim(),
                "prenom", (membre.getPrenom() == null ? "" : membre.getPrenom()).trim(),
                "dette", membre.getDetteSolidarite() == null ? BigDecimal.ZERO : membre.getDetteSolidarite());

        Map<String, String> message = new LinkedHashMap<>();
        // L'adresse du secrétaire général est son identifiant de connexion : il n'y en a pas
        // d'autre, et la recopier ailleurs la ferait vieillir.
        message.put("destinataire", posteRepository.findByIntitule(IntitulePoste.SECRETAIRE_GENERAL)
                .map(poste -> poste.getLogin()).orElse(""));
        message.put("objet", messages.text("reactivation.objet", valeurs));
        message.put("corps", messages.text("reactivation.corps", valeurs));
        return message;
    }

    /** Vrai si la valeur envoyée est différente de celle enregistrée, espaces et casse mis à part. */
    private static boolean aChange(String enregistree, String envoyee) {
        if (envoyee == null) {
            return false;
        }
        return enregistree == null || !enregistree.trim().equalsIgnoreCase(envoyee.trim());
    }

    /**
     * Rouvre un compte bloqué après une opération contestée (tâche T11). Les sessions restent
     * fermées : le titulaire se reconnecte, ce qui est voulu — s'il a signalé une opération
     * qu'il n'a pas faite, quelqu'un d'autre tenait peut-être une session ouverte.
     */
    public Membre debloquerCompte(String id) {
        Membre membre = membreRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        membre.setCompteBloque(false);
        membre.setDateBlocage(null);
        membre.setRaisonBlocage(null);
        log.info("[COMPTE] Compte {} debloque par {}", id, currentAccount.subject().orElse("inconnu"));
        // Journal des operations (tache T13).
        journal.record(ActionJournal.COMPTE_DEBLOQUE, "membre", id, id);
        return membreRepository.save(membre);
    }
}
