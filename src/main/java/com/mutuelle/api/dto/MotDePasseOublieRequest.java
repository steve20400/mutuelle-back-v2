package com.mutuelle.api.dto;

import com.mutuelle.api.entity.TypeCompte;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Demande de code pour un mot de passe oublié (tâche T10).
 *
 * <p>Le type de compte distingue les deux écrans de connexion : l'adresse d'un membre et
 * l'identifiant d'un poste du bureau sont tous deux des adresses courriel, et peuvent être la
 * même pour la personne qui occupe un poste. L'application sait de quel écran vient la demande ;
 * elle le dit, plutôt que de laisser le serveur deviner. Absent, il vaut MEMBRE.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MotDePasseOublieRequest {

    @NotBlank(message = "L'identifiant est obligatoire")
    private String login;

    private TypeCompte typeCompte;

    /** MEMBRE par défaut : c'est le cas de la très grande majorité des demandes. */
    public TypeCompte typeCompteOuMembre() {
        return typeCompte == null ? TypeCompte.MEMBRE : typeCompte;
    }
}
