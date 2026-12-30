package com.mutuelle.api.dto;

import com.mutuelle.api.entity.MoyenPaiement;
import com.mutuelle.api.entity.ChoixDePaiement;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandeAideRequest {
    @NotBlank(message = "L'identifiant du membre est obligatoire")
    private String membreId;

    @NotBlank(message = "Le type d'aide est obligatoire")
    private String typeAide;

    /**
     * Comment la personne paie, ou veut être payée : {@code MOBILE_MONEY} ou {@code ESPECES}
     * (tâche T19). Facultatif pour l'instant — une version de l'application qui ne l'envoie pas
     * continue de fonctionner, et l'opération est alors enregistrée sans moyen précisé.
     */
    private MoyenPaiement moyenPaiement;

    /** À qui les espèces sont remises. Obligatoire en espèces, interdit en Mobile Money. */
    private String remisA;

    /** Le choix tel que le serveur le vérifie et l'enregistre. */
    public ChoixDePaiement choixDePaiement() {
        return moyenPaiement == null && (remisA == null || remisA.isBlank())
                ? ChoixDePaiement.NON_PRECISE
                : new ChoixDePaiement(moyenPaiement, remisA);
    }
}
