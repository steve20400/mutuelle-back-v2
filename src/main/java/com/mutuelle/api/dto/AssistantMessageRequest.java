package com.mutuelle.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Une question posée à l'assistant, avec le fil de la discussion (tâche T14).
 *
 * <p>L'application envoie les derniers échanges pour que l'assistant comprenne « et ensuite ? »
 * ou « ce bouton-là ». Seuls les dix derniers sont transmis au fournisseur : au-delà, la
 * conversation coûte sans rien apporter.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssistantMessageRequest {

    /** Un tour de la discussion. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Message {

        /** « membre » pour ce que la personne a écrit, « assistant » pour ce qui lui a été répondu. */
        @NotBlank(message = "L'auteur du message est obligatoire")
        private String auteur;

        @NotBlank(message = "Le texte du message est obligatoire")
        @Size(max = 500, message = "Une question ne doit pas dépasser 500 caractères")
        private String texte;
    }

    @NotEmpty(message = "La discussion ne peut pas être vide")
    @Size(max = 40, message = "La discussion est trop longue")
    @Valid
    private List<Message> messages;

    /**
     * L'écran où se trouve la personne, tel que l'application le nomme. Facultatif : il aide
     * l'assistant à comprendre « ici » et « ce bouton ».
     */
    private String ecran;

    /** « fr » ou « en ». Français par défaut. */
    private String langue;
}
