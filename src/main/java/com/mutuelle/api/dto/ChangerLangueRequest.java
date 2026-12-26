package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Langue choisie par le membre (tâche T2).
 *
 * <p>Elle sert aux messages envoyés hors demande : courriels de rappel, notifications.
 * Pour une réponse à une demande, c'est l'en-tête {@code Accept-Language} qui décide.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangerLangueRequest {

    @NotBlank(message = "La langue est obligatoire")
    @Pattern(regexp = "fr|en", message = "Seuls le français (fr) et l'anglais (en) sont disponibles")
    private String langue;
}
