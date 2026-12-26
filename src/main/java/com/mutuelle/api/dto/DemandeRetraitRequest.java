package com.mutuelle.api.dto;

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
public class DemandeRetraitRequest {
    @NotBlank(message = "L'identifiant du membre est obligatoire")
    private String membreId;

    @NotNull(message = "Le montant du retrait est obligatoire")
    @DecimalMin(value = "0.01", message = "Le montant du retrait doit être strictement positif")
    // fraction = 2 et non 0 : l'API renvoie elle-même les montants avec deux décimales
    // (« 50000.00 »), et un client qui les recopie ne doit pas être refusé. Le refus des
    // centimes est une règle métier, verifiée par AmountLimits.requireWholeFrancs.
    @Digits(integer = 12, fraction = 2,
            message = "Le montant ne peut pas dépasser 12 chiffres")
    private BigDecimal montant;
}
