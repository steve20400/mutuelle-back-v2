package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Jeton d'un téléphone, envoyé à chaque connexion (tâche T8). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnregistrerAppareilRequest {

    @NotBlank(message = "Le jeton de l'appareil est obligatoire")
    private String jeton;

    @Pattern(regexp = "android|ios|windows", message = "Plateforme inconnue")
    private String plateforme;

    @Pattern(regexp = "fr|en", message = "Seuls le français (fr) et l'anglais (en) sont disponibles")
    private String langue;
}
