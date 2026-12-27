package com.mutuelle.api.dto;

import com.mutuelle.api.entity.TypeCompte;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Seconde étape du mot de passe oublié (tâche T10) : l'identifiant, le code reçu par courriel
 * et le nouveau mot de passe. L'identifiant est redemandé parce que la personne n'est pas
 * connectée : aucun jeton ne dit de quel compte il s'agit.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReinitialisationMotDePasseRequest {

    @NotBlank(message = "L'identifiant est obligatoire")
    private String login;

    private TypeCompte typeCompte;

    @NotBlank(message = "Le code est obligatoire")
    @Pattern(regexp = "\\d{6}", message = "Le code doit contenir exactement 6 chiffres")
    private String code;

    @NotBlank(message = "Le nouveau mot de passe est obligatoire")
    private String nouveauMotDePasse;

    /** MEMBRE par défaut, comme pour la demande de code. */
    public TypeCompte typeCompteOuMembre() {
        return typeCompte == null ? TypeCompte.MEMBRE : typeCompte;
    }
}
