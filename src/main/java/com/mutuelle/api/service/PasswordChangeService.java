package com.mutuelle.api.service;

import com.mutuelle.api.entity.ActionJournal;
import com.mutuelle.api.entity.ActionSecurite;
import com.mutuelle.api.entity.CodeUsageUnique;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.PasswordAccount;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PosteRepository;
import com.mutuelle.api.security.CurrentAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Les trois façons de changer un mot de passe (tâche T10).
 *
 * <p>Le logiciel reçu n'en offrait aucune qui tienne : un mot de passe oublié se réglait en
 * demandant au secrétariat de le changer en base, et un mot de passe changé ne fermait aucune
 * session — celui qui connaissait l'ancien restait connecté sur son téléphone, indéfiniment.</p>
 *
 * <ol>
 *   <li><b>En étant connecté</b> : le mot de passe actuel, puis un code reçu par courriel. Le
 *       mot de passe actuel seul ne suffit pas — il est précisément ce qu'un voleur de
 *       téléphone a sous la main ; le code exige l'accès à la boîte aux lettres.</li>
 *   <li><b>Oublié</b> : un code envoyé à l'adresse du compte, sans rien demander d'autre. La
 *       réponse est <b>la même que le compte existe ou non</b> : dire « adresse inconnue »
 *       donnerait à qui essaie des adresses la liste des membres de la mutuelle.</li>
 *   <li><b>Par le secrétaire général</b> : un mot de passe provisoire, pour les membres dont
 *       l'adresse n'est pas vérifiée — ils ne peuvent recevoir aucun code, et sans cette porte
 *       ils resteraient dehors. Quarante-deux des soixante et un membres sont dans ce cas.</li>
 * </ol>
 *
 * <p>Dans les trois cas, <b>toutes les sessions se ferment</b> : {@code versionJeton} est
 * incrémenté, et les jetons déjà en circulation deviennent caducs à la demande suivante. Et dans
 * les trois cas, un courriel part vers le titulaire — c'est son seul moyen d'apprendre qu'on a
 * pris la main sur son compte, puisque celui qui le fait ne l'avertira pas.</p>
 */
@Service
// Un refus est une issue normale : voir le commentaire de OneTimeCodeService.
@Transactional(noRollbackFor = BusinessException.class)
public class PasswordChangeService {

    private static final Logger log = LoggerFactory.getLogger(PasswordChangeService.class);

    /** Demandes de code tolérées par heure et par compte, pour l'oubli et le changement. */
    public static final int MAX_DEMANDES_PAR_HEURE = 3;

    /** Longueur d'un mot de passe provisoire, hors séparateurs. */
    private static final int LONGUEUR_PROVISOIRE = 12;

    /**
     * Alphabet des mots de passe provisoires : ni I, ni O, ni 0, ni 1. Ils sont dictés de vive
     * voix ou recopiés à la main par le secrétaire général, et confondre O et 0 coûterait un
     * aller-retour pour rien.
     */
    private static final String ALPHABET_PROVISOIRE = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final SecureRandom ALEA = new SecureRandom();

    private static final DateTimeFormatter HORODATAGE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm");

    private final MembreRepository membres;
    private final PosteRepository postes;
    private final OneTimeCodeService codes;
    private final PasswordService passwords;
    private final PasswordPolicy policy;
    private final MailService mails;
    private final LoginAttemptService loginAttempts;
    private final CurrentAccount currentAccount;
    private final AccountLookup comptes;
    private final AuditService journal;

    public PasswordChangeService(MembreRepository membres, PosteRepository postes,
                                 OneTimeCodeService codes, PasswordService passwords,
                                 PasswordPolicy policy, MailService mails,
                                 LoginAttemptService loginAttempts, CurrentAccount currentAccount,
                                 AccountLookup comptes, AuditService journal) {
        this.membres = membres;
        this.postes = postes;
        this.codes = codes;
        this.passwords = passwords;
        this.policy = policy;
        this.mails = mails;
        this.loginAttempts = loginAttempts;
        this.currentAccount = currentAccount;
        this.comptes = comptes;
        this.journal = journal;
    }

    // =========================================================================
    // 1. Changement par la personne connectée
    // =========================================================================

    /**
     * Vérifie le mot de passe actuel et envoie un code à l'adresse du compte.
     *
     * <p>Un mot de passe actuel faux compte comme un échec de connexion : cinq de suite
     * verrouillent le compte, comme à l'écran de connexion. Sans cela, un téléphone volé
     * déjà connecté offrirait un essai illimité sur le mot de passe.</p>
     */
    public void demanderLeChangement(String motDePasseActuel) {
        PasswordAccount compte = comptes.courant();
        loginAttempts.requireNotLocked(compte);
        if (motDePasseActuel == null || motDePasseActuel.isBlank()
                || !passwords.matches(motDePasseActuel, compte.getMotDePasse())) {
            BusinessException verrouille = loginAttempts.recordFailure(compte);
            throw verrouille != null ? verrouille : new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        loginAttempts.recordSuccess(compte);

        Membre titulaire = compte.titulaireJoignable()
                .orElseThrow(() -> new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED));

        // Ici le compte est connu et authentifié : un refus pour quota ne révèle rien, et dire
        // pourquoi rien n'arrive vaut mieux qu'un silence. L'oubli, lui, reste muet.
        String code = codes.emettre(compte.getTypeCompte(), compte.getId(),
                        CodeUsageUnique.Usage.CHANGEMENT_MOT_DE_PASSE, MAX_DEMANDES_PAR_HEURE)
                .orElseThrow(() -> new BusinessException(ErrorCode.TOO_MANY_CODE_REQUESTS,
                        "minutes", OneTimeCodeService.FENETRE_QUOTA.toMinutes()));

        if (!MailTextes.codeDeChangement(mails, titulaire, code)) {
            log.warn("[MOT DE PASSE] Code de changement non parti vers le compte {}", compte.getId());
        }
    }

    /** Vérifie le code reçu, écrit le nouveau mot de passe et ferme toutes les sessions. */
    public void confirmerLeChangement(String code, String nouveauMotDePasse) {
        PasswordAccount compte = comptes.courant();
        codes.consommer(compte.getTypeCompte(), compte.getId(),
                CodeUsageUnique.Usage.CHANGEMENT_MOT_DE_PASSE, code);
        appliquer(compte, nouveauMotDePasse, false);
        log.info("[MOT DE PASSE] Change par son titulaire : compte {}", compte.getId());
        // Journal de SECURITE, et non le journal general : un changement fait par le titulaire
        // lui-meme ne regarde que lui (tache T13). Le mot de passe n'y figure evidemment pas.
        journal.recordSecurity(compte.getTypeCompte(), compte.getId(), ActionSecurite.MOT_DE_PASSE_CHANGE);
    }

    // =========================================================================
    // 2. Mot de passe oublié
    // =========================================================================

    /**
     * Envoie un code à l'adresse du compte, s'il existe et si son adresse est vérifiée.
     *
     * <p><b>Ne lève jamais d'exception sur l'existence du compte.</b> Un « adresse inconnue »
     * donnerait à qui essaie des adresses au hasard la liste de celles qui sont inscrites —
     * c'est-à-dire la liste des membres de la mutuelle. L'appelant renvoie donc toujours la
     * même phrase : « si un compte correspond, un code a été envoyé ».</p>
     *
     * <p>Le quota épuisé est muet pour la même raison : un 429 ne se produirait que sur un
     * compte existant, et le dirait. La personne a déjà reçu jusqu'à trois courriels dans
     * l'heure, chacun portant un code encore utilisable.</p>
     */
    public void oublie(TypeCompte typeCompte, String login) {
        Optional<PasswordAccount> trouve = chercher(typeCompte, login);
        if (trouve.isEmpty()) {
            log.info("[MOT DE PASSE] Oubli demande pour un identifiant inconnu : reponse neutre");
            return;
        }
        PasswordAccount compte = trouve.get();
        Optional<Membre> titulaire = compte.titulaireJoignable();
        if (titulaire.isEmpty()) {
            // Adresse non vérifiée : aucun courriel ne part vers elle, c'est la règle de la
            // tâche T9. Le membre passe par le secrétaire général, qui lui donne un mot de
            // passe provisoire. La réponse reste la même, pour ne rien révéler.
            log.info("[MOT DE PASSE] Oubli sur le compte {} : adresse non verifiee, rien n'est envoye",
                    compte.getId());
            return;
        }
        Optional<String> code = codes.emettre(compte.getTypeCompte(), compte.getId(),
                CodeUsageUnique.Usage.MOT_DE_PASSE_OUBLIE, MAX_DEMANDES_PAR_HEURE);
        if (code.isEmpty()) {
            return;
        }
        if (!MailTextes.codeDOubli(mails, titulaire.get(), code.get())) {
            log.warn("[MOT DE PASSE] Code d'oubli non parti vers le compte {}", compte.getId());
        }
    }

    /**
     * Vérifie le code reçu par courriel et écrit le nouveau mot de passe.
     *
     * <p>Ici, en revanche, les erreurs sont dites : à ce stade la personne tient un code qu'elle
     * n'a pu recevoir que dans la boîte aux lettres du compte. Lui cacher qu'il est périmé ne
     * protégerait plus rien et l'empêcherait de comprendre.</p>
     */
    public void reinitialiser(TypeCompte typeCompte, String login, String code, String nouveauMotDePasse) {
        PasswordAccount compte = chercher(typeCompte, login)
                .orElseThrow(() -> new BusinessException(ErrorCode.CODE_NOT_REQUESTED));
        codes.consommer(compte.getTypeCompte(), compte.getId(),
                CodeUsageUnique.Usage.MOT_DE_PASSE_OUBLIE, code);
        appliquer(compte, nouveauMotDePasse, false);
        log.info("[MOT DE PASSE] Reinitialise apres oubli : compte {}", compte.getId());
        journal.recordSecurity(compte.getTypeCompte(), compte.getId(),
                ActionSecurite.MOT_DE_PASSE_REINITIALISE);
    }

    // =========================================================================
    // 3. Réinitialisation par le secrétaire général
    // =========================================================================

    /**
     * Attribue au membre un mot de passe provisoire, et le renvoie en clair <b>une seule
     * fois</b> : il n'est conservé nulle part, et le secrétaire général le transmet de vive
     * voix. Le membre devra le remplacer — {@code doitChangerMotDePasse} le signale à
     * l'application, qui ouvre l'écran de changement dès la connexion.
     *
     * <p>C'est la porte des membres sans adresse vérifiée, qui ne peuvent recevoir aucun code.
     * Elle est réservée au secrétaire général par {@code SecurityConfig}, et chaque usage laisse
     * une trace dans les journaux — le registre des actions du bureau est la tâche T13.</p>
     */
    public String reinitialiserParLeBureau(String membreId) {
        Membre membre = membres.findById(membreId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        String provisoire = engendrerUnMotDePasseProvisoire(membre);
        appliquer(membre, provisoire, true);
        log.info("[MOT DE PASSE] Reinitialisation par le bureau : compte {} par {}",
                membre.getId(), currentAccount.subject().orElse("inconnu"));
        // Celle-ci va au journal GENERAL : ce n'est plus la vie privee d'un titulaire, c'est
        // l'action d'un membre du bureau sur le compte d'un autre (tache T13).
        journal.record(ActionJournal.MOT_DE_PASSE_REINITIALISE_PAR_LE_BUREAU, "membre",
                membre.getId(), membre.getId());
        return provisoire;
    }

    // =========================================================================
    // Parties communes
    // =========================================================================
    /**
     * Pose un nouveau mot de passe sur un compte déjà identifié par l'appelant, <b>sans
     * l'enregistrer</b> (tâche T10).
     *
     * <p>Point d'entrée des routes antérieures à cette tâche — activation du compte, changement
     * depuis « Mon compte », modification d'un poste — qui vérifient elles-mêmes le droit
     * d'agir, modifient d'autres champs au passage, puis enregistrent une fois. Elles obtiennent
     * ainsi les mêmes règles de mot de passe, la même fermeture des sessions et le même
     * avertissement par courriel : une règle qu'une seule route applique se contourne par les
     * autres.</p>
     *
     * <p><b>C'est à l'appelant d'enregistrer</b>, et une seule fois. Enregistrer ici en plus
     * ferait deux écritures successives du même membre, que le contrôle de concurrence de la
     * version 1.11 refuse à juste titre : la seconde travaillerait sur une version périmée.</p>
     */
    public void preparerNouveauMotDePasse(PasswordAccount compte, String nouveauMotDePasse) {
        preparer(compte, nouveauMotDePasse, false);
    }

    /**
     * Pose le nouveau mot de passe, ferme les sessions ouvertes, lève le verrou des tentatives
     * ratées et avertit le titulaire. Les quatre vont ensemble : poser le mot de passe sans
     * fermer les sessions laisserait l'ancien titulaire connecté, et sans avertir, un vol de
     * compte passerait inaperçu. Rien n'est enregistré : voir
     * {@link #preparerNouveauMotDePasse}.
     */
    private void preparer(PasswordAccount compte, String nouveauMotDePasse, boolean provisoire) {
        policy.verifier(nouveauMotDePasse, compte);
        if (passwords.matches(nouveauMotDePasse, compte.getMotDePasse())) {
            throw new BusinessException(ErrorCode.PASSWORD_SAME_AS_OLD);
        }
        compte.setMotDePasse(passwords.encode(nouveauMotDePasse));
        compte.setDoitChangerMotDePasse(provisoire);
        fermerLesSessions(compte);
        // Le verrou des tentatives ratées tombe : retrouver son mot de passe est précisément la
        // façon légitime de rouvrir un compte bloqué. Les compteurs sont remis à la main plutôt
        // que par LoginAttemptService.recordSuccess, qui enregistrerait de son côté — une
        // écriture de plus, et le contrôle de concurrence refuserait celle de l'appelant.
        compte.setFailedLoginAttempts(0);
        compte.setLoginLockedUntil(null);
        // « compteVerifie » n'est pas touché ici : dans le logiciel reçu, il marque l'activation
        // du compte par son titulaire, et c'est la route d'activation qui le pose. Le poser à
        // chaque écriture rendrait l'ancien mot de passe obligatoire après une simple
        // modification de fiche par le secrétaire général — un comportement sans rapport avec
        // cette tâche.

        // L'avertissement part avant l'enregistrement de l'appelant. Si celui-ci échouait, le
        // titulaire recevrait un avis pour un changement qui n'a pas eu lieu ; l'avis l'invite
        // à prévenir le secrétaire général, ce qui ne porte pas à conséquence. L'inverse — un
        // changement effectué sans avertissement — laisserait un vol de compte invisible.
        compte.titulaireJoignable().ifPresent(titulaire ->
                MailTextes.motDePasseChange(mails, titulaire, LocalDateTime.now().format(HORODATAGE)));
    }

    /** Pose le nouveau mot de passe <b>et</b> l'enregistre : les routes propres à cette tâche. */
    private void appliquer(PasswordAccount compte, String nouveauMotDePasse, boolean provisoire) {
        preparer(compte, nouveauMotDePasse, provisoire);
        enregistrer(compte);
    }

    /**
     * Rend caducs tous les jetons déjà délivrés à ce compte. Ils portent l'ancien numéro ; le
     * filtre qui les lit refusera le suivant, sur tous les téléphones à la fois.
     */
    private void fermerLesSessions(PasswordAccount compte) {
        int version = compte.getVersionJeton() == null ? 0 : compte.getVersionJeton();
        compte.setVersionJeton(version + 1);
    }

    /** Le compte désigné par cet identifiant de connexion, s'il existe. */
    private Optional<PasswordAccount> chercher(TypeCompte typeCompte, String login) {
        if (login == null || login.isBlank()) {
            return Optional.empty();
        }
        if (typeCompte == TypeCompte.POSTE) {
            return postes.findByLogin(login.trim()).map(PasswordAccount.class::cast);
        }
        return membres.findByCouriel(login.trim()).map(PasswordAccount.class::cast);
    }

    private void enregistrer(PasswordAccount compte) {
        if (compte instanceof Poste poste) {
            postes.save(poste);
        } else {
            membres.save((Membre) compte);
        }
    }

    /**
     * Un mot de passe provisoire de douze caractères, en trois groupes de quatre pour qu'il se
     * dicte sans erreur. Il est réengendré dans le cas improbable où le hasard y placerait un
     * fragment du nom du membre, que la règle des mots de passe refuse.
     */
    /**
     * Tire au sort un mot de passe provisoire acceptable pour ce compte.
     *
     * <p>Rendu public pour la création d'un membre (tâche T10) : jusqu'ici, seule la
     * réinitialisation par le bureau en tirait un, et la création posait le même mot de passe pour
     * tout le monde — publié qui plus est dans le code de l'application mobile.</p>
     */
    public String engendrerUnMotDePasseProvisoire(Membre membre) {
        for (int essai = 0; essai < 5; essai++) {
            StringBuilder mot = new StringBuilder(LONGUEUR_PROVISOIRE + 2);
            for (int i = 0; i < LONGUEUR_PROVISOIRE; i++) {
                if (i > 0 && i % 4 == 0) {
                    mot.append('-');
                }
                mot.append(ALPHABET_PROVISOIRE.charAt(ALEA.nextInt(ALPHABET_PROVISOIRE.length())));
            }
            String candidat = mot.toString();
            try {
                policy.verifier(candidat, membre);
                return candidat;
            } catch (BusinessException refus) {
                log.debug("[MOT DE PASSE] Mot de passe provisoire reengendre : {}", refus.code());
            }
        }
        throw new BusinessException(ErrorCode.INTERNAL_ERROR);
    }
}
