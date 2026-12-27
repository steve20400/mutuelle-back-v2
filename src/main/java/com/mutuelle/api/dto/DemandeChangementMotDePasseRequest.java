package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Première étape du changement de mot de passe par son titulaire (tâche T10) : le mot de passe
 * actuel, qui déclenche l'envoi d'un code à l'adresse du compte.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandeChangementMotDePasseRequest {

    @NotBlank(message = "Le mot de passe actuel est obligatoire")
    private String motDePasseActuel;
}
