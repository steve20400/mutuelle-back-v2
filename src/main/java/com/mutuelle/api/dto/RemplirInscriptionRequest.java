package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * La fiche que la personne invitée remplit elle-même (tâche T18).
 *
 * <p>L'adresse n'y figure pas : c'est celle qui a reçu le lien, et la laisser modifiable
 * reviendrait à permettre d'inscrire quelqu'un d'autre avec une invitation reçue par erreur.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RemplirInscriptionRequest {

    @NotBlank(message = "Le nom est obligatoire")
    @Size(max = 100, message = "Le nom ne doit pas dépasser 100 caractères")
    private String nom;

    @Size(max = 100, message = "Le prénom ne doit pas dépasser 100 caractères")
    private String prenom;

    @NotBlank(message = "Le téléphone est obligatoire")
    @Pattern(regexp = "^[0-9+ ]{8,20}$", message = "Le téléphone doit contenir entre 8 et 20 chiffres")
    private String telephone;
}
