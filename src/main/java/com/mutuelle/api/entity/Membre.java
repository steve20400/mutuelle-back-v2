package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.math.BigDecimal;

@Entity
@Table(name = "membres")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Membre implements PinHolder, LockableAccount, PasswordAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    /**
     * Compteur de modifications, géré par Hibernate (tâche T0). Deux validations
     * simultanées de la même ligne ne peuvent plus aboutir toutes les deux : la
     * seconde ne retrouve pas sa version et reçoit 409 OPERATION_ALREADY_PROCESSED.
     * Jamais renseigné à la main.
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @NotBlank(message = "Le nom est obligatoire")
    @Column(name = "nom", nullable = false)
    private String nom;

    @Column(name = "prenom")
    private String prenom;

    @NotBlank(message = "L'adresse courriel est obligatoire")
    @Email(message = "L'adresse courriel doit respecter le format valide")
    @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$", message = "L'adresse courriel doit respecter le format valide")
    // CITEXT (PostgreSQL) : comparaison et unicité sans tenir compte des majuscules, comme sous MySQL
    @Column(name = "couriel", nullable = false, unique = true, columnDefinition = "citext")
    private String couriel;

    @NotBlank(message = "Le téléphone est obligatoire")
    @Pattern(
            regexp = "^(?:\\+?237)?[26]\\d{8}$",
            message = "Le téléphone doit être un numéro camerounais valide (mobile 6XXXXXXXX ou Camtel 2XXXXXXXX)"
    )
    @Column(name = "telephone", nullable = false, length = 50)
    private String telephone;

    @Pattern(regexp = "^.*\\.(jpe?g|png)$", message = "La photo doit être au format JPEG, JPG ou PNG")
    @Column(name = "photo", length = 512)
    private String photo;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "mot_de_passe", nullable = false)
    private String motDePasse;

    @Column(name = "compte_verifie", nullable = false)
    @Builder.Default
    private Boolean compteVerifie = false;

    @Column(name = "inscription_payee", nullable = false)
    @Builder.Default
    private Boolean inscriptionPayee = false;

    @Column(name = "solidarite_payee", nullable = false)
    @Builder.Default
    private Boolean solidaritePayee = false;

    @Column(name = "dette_solidarite", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal detteSolidarite = BigDecimal.ZERO;

    @Column(name = "dette_inscription", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal detteInscription = BigDecimal.ZERO;

    @Column(name = "epargne", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal epargne = BigDecimal.ZERO;

    @Column(name = "interet", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal interet = BigDecimal.ZERO;

    @Column(name = "dette", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal dette = BigDecimal.ZERO;

    /**
     * Langue dans laquelle écrire à ce membre quand aucune demande n'est en cours
     * (courriel de rappel, notification) : « fr » ou « en » (tâche T2). Pour une réponse
     * à une demande, c'est l'en-tête Accept-Language qui décide, pas cette colonne.
     */
    @Column(name = "langue_preferee", nullable = false, length = 2)
    @Builder.Default
    private String languePreferee = "fr";

    // --- Vérification de l'adresse courriel (tâche T9) -----------------------
    // Tant qu'elle n'est pas vérifiée, rien d'autre que le code n'y est envoyé : sur les
    // 61 vrais membres, 42 ont une adresse fictive saisie pour remplir le formulaire.

    @Column(name = "courriel_verifie", nullable = false)
    @Builder.Default
    private Boolean courrielVerifie = false;

    @Column(name = "date_verification_courriel")
    private LocalDateTime dateVerificationCourriel;

    // --- Sessions et mot de passe provisoire (tâche T10) ---------------------

    /**
     * Numéro recopié dans chaque jeton délivré. L'incrémenter rend caducs d'un coup tous
     * les jetons déjà en circulation : c'est ce qui ferme réellement les sessions ouvertes
     * sur les autres téléphones quand le mot de passe change.
     */
    @JsonIgnore
    @Column(name = "version_jeton", nullable = false)
    @Builder.Default
    private Integer versionJeton = 0;

    /** Mot de passe provisoire : à changer à la prochaine connexion. */
    @Column(name = "doit_changer_mot_de_passe", nullable = false)
    @Builder.Default
    private Boolean doitChangerMotDePasse = false;

    // --- Blocage après contestation d'une opération (tâche T11) --------------

    /**
     * Compte fermé parce que le titulaire a déclaré ne pas être à l'origine d'une opération
     * déjà exécutée. Il le reste jusqu'à ce que le bureau ait traité l'incident : à la
     * différence du verrouillage de la tâche T7, aucun délai ne le lève.
     */
    @Column(name = "compte_bloque", nullable = false)
    @Builder.Default
    private Boolean compteBloque = false;

    @Column(name = "date_blocage")
    private LocalDateTime dateBlocage;

    @Column(name = "raison_blocage", length = 200)
    private String raisonBlocage;

    // --- Code secret du compte (tâche T4) -----------------------------------
    // Jamais en clair, jamais renvoyé : seul le serveur le vérifie.

    @JsonIgnore
    @Column(name = "pin_hash", length = 100)
    private String pinHash;

    @JsonIgnore
    @Column(name = "pin_failed_attempts", nullable = false)
    @Builder.Default
    private Integer pinFailedAttempts = 0;

    @JsonIgnore
    @Column(name = "pin_locked_until")
    private LocalDateTime pinLockedUntil;

    @Column(name = "etat", nullable = false, length = 50)
    @Builder.Default
    private String etat = "a jour";

    /**
     * Mot de passe provisoire, rendu <b>une seule fois</b> à la création du compte (tâche T10).
     *
     * <p>Jamais enregistré : seule son empreinte l'est, comme tout mot de passe. Il n'est posé que
     * sur la réponse de la création, pour que le secrétaire général puisse le transmettre — partout
     * ailleurs il est absent de la réponse, et non pas nul.</p>
     */
    @Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String motDePasseProvisoire;

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @UpdateTimestamp
    @Column(name = "date_derniere_connexion", nullable = false)
    private LocalDateTime dateDerniereConnexion;

    /**
     * Solidarité soldée quand il ne reste rien à verser (F1-01). Déduite de la dette au lieu
     * d'être lue dans la colonne : un drapeau resté à faux avec une dette nulle bloquait les
     * prêts et les aides sans que le membre puisse rien verser.
     */
    public Boolean getSolidaritePayee() {
        return detteSolidarite == null || detteSolidarite.signum() <= 0;
    }

    /**
     * Vrai quand le compte est désactivé (tâche T20) : sa dette de solidarité a atteint le seuil.
     *
     * <p>Désactivé, <b>jamais supprimé</b>. Le membre continue de se connecter et de voir son
     * compte — c'est d'ailleurs sur son écran d'accueil qu'il apprend la situation. Il peut
     * encore <b>payer</b>, puisque c'est ainsi qu'il en sortira ; il ne peut plus
     * <b>demander</b>. Il est exclu du renflouement à l'ouverture d'un exercice, et les pénalités
     * de retard continuent de courir sur ses emprunts en cours.</p>
     */
    @JsonIgnore
    public boolean estDesactive() {
        return ETAT_INACTIF.equals(etat);
    }

    /**
     * Dette de solidarité à partir de laquelle le compte est désactivé (tâche T20).
     *
     * <p>Appliquée <b>dès que la dette l'atteint</b>, sans attendre la fin de l'exercice : elle
     * ne peut l'atteindre qu'en s'accumulant, et attendre reviendrait à laisser demander un prêt
     * à quelqu'un qui doit déjà un quart de million.</p>
     *
     * <p>Le montant se règle désormais <b>en assemblée</b> : il est dans les paramètres généraux,
     * et {@link SeuilDesactivation} le rend lisible depuis ce rappel JPA, qui ne peut recevoir
     * aucun service par injection.</p>
     */
    public static BigDecimal seuilDesactivation() {
        return SeuilDesactivation.valeur();
    }

    /** Valeur de {@code etat} pour un compte désactivé. */
    public static final String ETAT_INACTIF = "Inactif";

    @PrePersist
    @PreUpdate
    public void mettreAJourEtat() {
        BigDecimal dette = this.detteSolidarite;
        if (dette == null) {
            dette = BigDecimal.ZERO;
        }
        if (dette.compareTo(seuilDesactivation()) >= 0) {
            this.etat = ETAT_INACTIF;
        } else if (dette.compareTo(BigDecimal.ZERO) > 0) {
            this.etat = "non a jour";
        } else {
            this.etat = "a jour";
        }
    }

    // --- Verrouillage de la connexion (tâche T7) -----------------------------

    @JsonIgnore
    @Column(name = "failed_login_attempts", nullable = false)
    @Builder.Default
    private Integer failedLoginAttempts = 0;

    @JsonIgnore
    @Column(name = "login_locked_until")
    private LocalDateTime loginLockedUntil;

    /** Nom de connexion d'un membre : son adresse courriel. */
    @Override
    public String getLoginName() {
        return couriel;
    }

    /** {@inheritDoc} Un compte membre se range sous MEMBRE. */
    @Override
    @JsonIgnore
    public TypeCompte getTypeCompte() {
        return TypeCompte.MEMBRE;
    }

    /** {@inheritDoc} Pour un membre, le titulaire est le membre lui-même. */
    @Override
    @JsonIgnore
    public Membre getTitulaire() {
        return this;
    }
}
