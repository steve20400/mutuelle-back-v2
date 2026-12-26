package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Code secret oublié : le mot de passe du compte remplace l'ancien code (tâche T4).
 * C'est aussi la seule façon de sortir d'un blocage avant la fin des quinze minutes.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReinitialiserPinRequest {

    @NotBlank(message = "Le mot de passe est obligatoire")
    private String password;

    @NotBlank(message = "Le nouveau code secret est obligatoire")
    @Pattern(regexp = PinRequest.FORMAT, message = "Le code secret doit contenir exactement 4 chiffres")
    private String newPin;
}
