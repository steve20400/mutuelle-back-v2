package com.mutuelle.api.dto;

import com.mutuelle.api.entity.MoyenPaiement;
import com.mutuelle.api.entity.ChoixDePaiement;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RemboursementRequest {
    @NotBlank(message = "L'identifiant de l'emprunt est obligatoire")
    private String pretId;

    @NotNull(message = "Le montant du remboursement est obligatoire")
    @DecimalMin(value = "0.01", message = "Le montant du remboursement doit être strictement positif")
    // fraction = 2 et non 0 : l'API renvoie elle-même les montants avec deux décimales
    // (« 50000.00 »), et un client qui les recopie ne doit pas être refusé. Le refus des
    // centimes est une règle métier, verifiée par AmountLimits.requireWholeFrancs.
    @Digits(integer = 12, fraction = 2,
            message = "Le montant ne peut pas dépasser 12 chiffres")
    private BigDecimal montant;

    /**
     * Comment la personne paie, ou veut être payée : {@code MOBILE_MONEY} ou {@code ESPECES}
     * (tâche T19). Facultatif pour l'instant — une version de l'application qui ne l'envoie pas
     * continue de fonctionner, et l'opération est alors enregistrée sans moyen précisé.
     */
    private MoyenPaiement moyenPaiement;

    /** À qui les espèces sont remises. Obligatoire en espèces, interdit en Mobile Money. */
    private String remisA;

    /** Le choix tel que le serveur le vérifie et l'enregistre. */
    public ChoixDePaiement choixDePaiement() {
        return moyenPaiement == null && (remisA == null || remisA.isBlank())
                ? ChoixDePaiement.NON_PRECISE
                : new ChoixDePaiement(moyenPaiement, remisA);
    }
}
