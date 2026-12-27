package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Seconde étape du changement de mot de passe par son titulaire (tâche T10) : le code reçu par
 * courriel et le nouveau mot de passe.
 *
 * <p>La longueur n'est pas vérifiée ici mais par {@code PasswordPolicy} : les règles du mot de
 * passe valent pour toutes les routes qui en écrivent un, et une règle posée sur un seul
 * formulaire se contourne par les autres.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmationChangementMotDePasseRequest {

    @NotBlank(message = "Le code est obligatoire")
    @Pattern(regexp = "\\d{6}", message = "Le code doit contenir exactement 6 chiffres")
    private String code;

    @NotBlank(message = "Le nouveau mot de passe est obligatoire")
    private String nouveauMotDePasse;
}
