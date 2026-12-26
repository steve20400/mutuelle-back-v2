package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Code secret à enregistrer ou à vérifier (tâche T4). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PinRequest {

    /** Quatre chiffres : c'est ce que l'application propose de saisir. */
    public static final String FORMAT = "\\d{4}";

    @NotBlank(message = "Le code secret est obligatoire")
    @Pattern(regexp = FORMAT, message = "Le code secret doit contenir exactement 4 chiffres")
    private String pin;
}
