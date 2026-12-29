package com.mutuelle.api.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Une ligne du journal des opérations (tâche T13).
 *
 * <p><b>En ajout seulement.</b> Un déclencheur refuse tout {@code UPDATE} et tout {@code DELETE}
 * du côté de la base : un journal qu'on peut réécrire ne prouve rien. Ni un bogue de notre part,
 * ni un membre du bureau mal intentionné, ni quelqu'un qui aurait la main sur l'application ne
 * peuvent effacer une ligne. Il n'y a donc, volontairement, <b>aucune méthode de modification ni
 * de suppression</b> exposée nulle part dans le code.</p>
 *
 * <p>L'intitulé du poste est recopié dans la ligne, et non seulement son identifiant : un poste
 * change de titulaire d'un exercice à l'autre, et la ligne doit rester lisible telle qu'elle a
 * été écrite.</p>
 */
@Entity
@Table(name = "journal_operations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LigneJournal {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @CreationTimestamp
    @Column(name = "date_action", nullable = false, updatable = false)
    private LocalDateTime dateAction;

    /** MEMBRE, POSTE, ou SYSTEME pour ce que le serveur fait de lui-même (rappels, échéances). */
    @Column(name = "type_acteur", nullable = false, length = 10)
    private String typeActeur;

    @Column(name = "acteur_id", length = 36)
    private String acteurId;

    /** Intitulé du poste au moment de l'action, ou « MEMBRE ». */
    @Column(name = "role_acteur", length = 40)
    private String roleActeur;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 60)
    private ActionJournal action;

    /** Famille de l'objet touché : versement, sortie, membre, parametres… */
    @Column(name = "type_cible", length = 20)
    private String typeCible;

    @Column(name = "cible_id", length = 36)
    private String cibleId;

    /** Le membre concerné par l'acte, qui n'est pas toujours celui qui agit. */
    @Column(name = "membre_id", length = 36)
    private String membreId;

    @Column(name = "montant", precision = 15, scale = 2)
    private BigDecimal montant;

    @Column(name = "statut_avant", length = 50)
    private String statutAvant;

    @Column(name = "statut_apres", length = 50)
    private String statutApres;

    /**
     * Ce que l'action a de particulier : l'ancienne et la nouvelle valeur d'un paramètre, par
     * exemple. <b>Jamais de valeur secrète</b> — ni mot de passe, ni code, ni jeton.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details", columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> details = new HashMap<>();

    @Column(name = "adresse_ip", length = 45)
    private String adresseIp;

    /** Ce que le téléphone a annoncé de lui-même, tronqué : utile pour reconnaître un appareil. */
    @Column(name = "appareil", length = 200)
    private String appareil;
}
