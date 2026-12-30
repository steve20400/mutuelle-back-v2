package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Paiement conduit par un opérateur de téléphonie (tâche T16).
 *
 * <p>La tâche T19 a enregistré le <i>choix</i> du moyen de paiement ; celle-ci conduit réellement
 * le paiement. Les deux opérateurs suivent le même schéma : <b>on demande, la réponse arrive plus
 * tard</b>. Un paiement est donc un objet qui vit, et non un appel dont on lit le résultat.</p>
 *
 * <p><b>Rien n'est crédité sur la foi de la réponse immédiate.</b> « 202 Accepted » veut dire que
 * la demande est reçue, pas que le membre a tapé son code. L'état reste {@link EtatPaiement#DEMANDE}
 * jusqu'à une confirmation obtenue en réinterrogeant l'opérateur.</p>
 */
@Entity
@Table(name = "paiements_operateur")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaiementOperateur {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    /**
     * Référence envoyée à l'opérateur, et <b>clé d'idempotence</b>.
     *
     * <p>Elle est <b>dérivée de l'opération</b> et non tirée au hasard : rejouer une demande avec
     * une nouvelle référence ferait payer deux fois le membre, l'opérateur y voyant deux paiements
     * distincts. Deux appels pour la même opération portent donc la même référence, et l'unicité
     * en base achève de l'empêcher.</p>
     */
    @Column(name = "reference", nullable = false, updatable = false, length = 36)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_operation", nullable = false, updatable = false, length = 20)
    private TypeOperation typeOperation;

    @Column(name = "operation_id", nullable = false, updatable = false, length = 36)
    private String operationId;

    @Column(name = "membre_id", nullable = false, updatable = false, length = 36)
    private String membreId;

    @Enumerated(EnumType.STRING)
    @Column(name = "operateur", nullable = false, updatable = false, length = 20)
    private Operateur operateur;

    @Column(name = "montant", nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    /** Numéro débité. Celui du membre le plus souvent, mais pas forcément : on garde celui-là. */
    @Column(name = "numero", nullable = false, length = 20)
    private String numero;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    @Builder.Default
    private EtatPaiement etat = EtatPaiement.DEMANDE;

    /**
     * SHA-256 du jeton placé dans l'adresse de rappel. Le jeton lui-même n'est jamais conservé.
     *
     * <p>L'adresse de rappel est publique : n'importe qui peut y annoncer « paiement abouti ».
     * Le jeton permet de reconnaître un rappel qui vient bien de l'opérateur — mais il ne porte
     * jamais la décision : on réinterroge l'opérateur avant de créditer quoi que ce soit.</p>
     */
    @JsonIgnore
    @Column(name = "jeton_rappel_empreinte", length = 64)
    private String jetonRappelEmpreinte;

    /** Dernière réponse de l'opérateur, telle quelle : c'est ce qui permet de comprendre après coup. */
    @JsonIgnore
    @Column(name = "derniere_reponse", columnDefinition = "TEXT")
    private String derniereReponse;

    @Column(name = "date_demande", nullable = false, updatable = false)
    private LocalDateTime dateDemande;

    @Column(name = "date_resultat")
    private LocalDateTime dateResultat;

    @Column(name = "date_derniere_interrogation")
    private LocalDateTime dateDerniereInterrogation;

    /**
     * Référence stable d'une opération : le même couple donne toujours le même identifiant.
     *
     * <p>Les deux opérateurs veulent un identifiant au format UUID. On le <b>dérive</b> de
     * l'opération par une empreinte, au lieu d'en tirer un au hasard, pour que deux tentatives sur
     * la même opération ne deviennent jamais deux paiements chez l'opérateur.</p>
     */
    public static String referenceDe(TypeOperation type, String operationId) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] empreinte = sha.digest((type.name() + ':' + operationId).getBytes(StandardCharsets.UTF_8));
            long haut = 0;
            long bas = 0;
            for (int i = 0; i < 8; i++) {
                haut = (haut << 8) | (empreinte[i] & 0xFFL);
                bas = (bas << 8) | (empreinte[i + 8] & 0xFFL);
            }
            return new UUID(haut, bas).toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 absent de la machine virtuelle", impossible);
        }
    }

    /** Le paiement attend toujours sa réponse. */
    @JsonIgnore
    public boolean enAttente() {
        return etat != null && etat.enAttente();
    }
}
