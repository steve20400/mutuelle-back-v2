package com.mutuelle.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Les adresses à inviter à s'inscrire (tâche T18).
 *
 * <p>Plusieurs d'un coup : la mutuelle vise deux cents membres, et le secrétaire général n'a pas
 * à recommencer l'opération deux cents fois.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InviterRequest {

    @NotEmpty(message = "Au moins une adresse est obligatoire")
    @Size(max = 50, message = "Cinquante adresses au maximum à la fois")
    private List<@Email(message = "Adresse courriel invalide") String> courriels;
}
