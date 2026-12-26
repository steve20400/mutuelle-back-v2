package com.mutuelle.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DemandeInscriptionRequest {

    @NotBlank(message = "L'identifiant du membre est obligatoire")
    private String membreId;

    @NotNull(message = "Le montant est obligatoire")
    @DecimalMin(value = "0.01", message = "Le montant doit être strictement positif")
    // fraction = 2 et non 0 : l'API renvoie elle-même les montants avec deux décimales
    // (« 50000.00 »), et un client qui les recopie ne doit pas être refusé. Le refus des
    // centimes est une règle métier, verifiée par AmountLimits.requireWholeFrancs.
    @Digits(integer = 12, fraction = 2,
            message = "Le montant ne peut pas dépasser 12 chiffres")
    private BigDecimal montant;
}
