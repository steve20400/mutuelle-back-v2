package com.mutuelle.api.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Une ligne du journal de sécurité, que <b>seul le titulaire du compte</b> voit (tâche T13).
 *
 * <p>Séparé du journal des opérations : les connexions d'une personne et ses changements de mot
 * de passe ne regardent pas le bureau. En ajout seulement, comme l'autre.</p>
 */
@Entity
@Table(name = "journal_securite")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LigneJournalSecurite {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @CreationTimestamp
    @Column(name = "date_action", nullable = false, updatable = false)
    private LocalDateTime dateAction;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_compte", nullable = false, length = 10)
    private TypeCompte typeCompte;

    @Column(name = "compte_id", nullable = false, length = 36)
    private String compteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 60)
    private ActionSecurite action;

    @Column(name = "adresse_ip", length = 45)
    private String adresseIp;

    @Column(name = "appareil", length = 200)
    private String appareil;
}
