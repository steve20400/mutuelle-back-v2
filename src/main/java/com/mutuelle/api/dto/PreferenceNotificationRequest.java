package com.mutuelle.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import com.mutuelle.api.entity.TypeNotification;

/** Préférence d'un compte pour un type de notification (tâche T8). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreferenceNotificationRequest {

    @NotNull(message = "Le type de notification est obligatoire")
    private TypeNotification type;

    private Boolean push;

    private Boolean courriel;

    /** Nom du canal Android, qui porte le son. */
    @Pattern(regexp = "mutuelle-default|mutuelle-bell|mutuelle-drum|mutuelle-silent",
            message = "Son inconnu")
    private String son;
}
