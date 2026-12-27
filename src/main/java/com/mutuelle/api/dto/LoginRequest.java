package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoginRequest {

    /**
     * Jeton du contrôle anti-robot, obtenu par l'application sur la page {@code /captcha}
     * (tâche T7). Facultatif : il n'est exigé que si le contrôle est activé, et selon le
     * mode, qu'après un premier mot de passe faux.
     */
    private String captchaToken;

    @NotBlank(message = "L'identifiant/login est obligatoire")
    private String login;

    @NotBlank(message = "Le mot de passe est obligatoire")
    private String password;
}
