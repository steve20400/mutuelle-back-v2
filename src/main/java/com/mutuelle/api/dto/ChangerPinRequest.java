package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Changement du code secret : l'ancien est exigé (tâche T4). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangerPinRequest {

    @NotBlank(message = "Le code secret actuel est obligatoire")
    private String currentPin;

    @NotBlank(message = "Le nouveau code secret est obligatoire")
    @Pattern(regexp = PinRequest.FORMAT, message = "Le code secret doit contenir exactement 4 chiffres")
    private String newPin;
}
