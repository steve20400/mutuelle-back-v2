package com.mutuelle.api.dto;

import com.mutuelle.api.entity.Operateur;
import com.mutuelle.api.entity.TypeOperation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * Demande de prélèvement chez un opérateur, pour une opération déjà enregistrée (tâche T16).
 *
 * <p>Il n'y a pas de montant : il vient de l'opération. Le laisser passer dans la demande
 * permettrait de prélever une somme sans rapport avec ce que le membre a déclaré.</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LancerPaiementRequest {

    @NotNull(message = "Le type d'opération est obligatoire")
    private TypeOperation typeOperation;

    @NotBlank(message = "L'identifiant de l'opération est obligatoire")
    private String operationId;

    @NotNull(message = "L'opérateur est obligatoire")
    private Operateur operateur;

    /** Numéro à débiter. Neuf chiffres, avec ou sans l'indicatif du Cameroun. */
    @NotBlank(message = "Le numéro de téléphone est obligatoire")
    private String numero;
}
