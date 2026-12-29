package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Le motif d'un refus, obligatoire depuis la tâche T15.
 *
 * <p>Avant, les routes de refus ne prenaient aucun corps : le membre voyait « demande refusée »
 * sans savoir pourquoi, et n'avait d'autre recours que d'aller demander. Le minimum de dix
 * caractères n'est pas une coquetterie — « non » n'est pas un motif, et c'est le membre qui paie
 * le temps perdu à comprendre.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MotifRefusRequest {

    @NotBlank(message = "Le motif du refus est obligatoire")
    @Size(min = 10, max = 300, message = "Le motif doit faire entre 10 et 300 caractères")
    private String motif;
}
