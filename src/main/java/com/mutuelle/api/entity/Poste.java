package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "postes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Poste implements PinHolder, LockableAccount, PasswordAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @NotNull(message = "L'intitulé du poste est obligatoire")
    @Enumerated(EnumType.STRING)
    @Column(name = "intitule", nullable = false, unique = true, length = 50)
    private IntitulePoste intitule;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @NotBlank(message = "Le login est obligatoire")
    @Email(message = "Le login doit respecter le format d'une adresse courriel")
    @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$", message = "Le login doit respecter le format d'une adresse courriel")
    // CITEXT (PostgreSQL) : comparaison et unicité sans tenir compte des majuscules, comme sous MySQL
    @Column(name = "login", nullable = false, unique = true, columnDefinition = "citext")
    private String login;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "mot_de_passe", nullable = false)
    private String motDePasse;

    /**
     * Mot de passe actuel, exigé pour changer le mot de passe ou l'identifiant du poste.
     * Lu dans la requête, jamais renvoyé ni enregistré.
     */
    @Transient
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String ancienMotDePasse;

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @UpdateTimestamp
    @Column(name = "date_derniere_connexion", nullable = false)
    private LocalDateTime dateDerniereConnexion;

    @NotNull(message = "Le membre occupant le poste est obligatoire")
    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "membre_id", nullable = false)
    private Membre membre;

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

    // --- Verrouillage de la connexion (tâche T7) -----------------------------

    @JsonIgnore
    @Column(name = "failed_login_attempts", nullable = false)
    @Builder.Default
    private Integer failedLoginAttempts = 0;

    @JsonIgnore
    @Column(name = "login_locked_until")
    private LocalDateTime loginLockedUntil;

    /** Nom de connexion d'un poste du bureau : son identifiant. */
    @Override
    public String getLoginName() {
        return login;
    }

    /** {@inheritDoc} Un compte du bureau se range sous POSTE. */
    @Override
    @JsonIgnore
    public TypeCompte getTypeCompte() {
        return TypeCompte.POSTE;
    }

    /** {@inheritDoc} Pour un poste, on écrit au membre qui l'occupe. */
    @Override
    @JsonIgnore
    public Membre getTitulaire() {
        return membre;
    }
}
