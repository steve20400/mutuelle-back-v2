package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.AssistantMessageRequest;
import com.mutuelle.api.service.AssistantClient;
import com.mutuelle.api.service.AssistantService;
import com.mutuelle.api.security.CurrentAccount;
import jakarta.validation.Valid;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * L'assistant qui guide dans l'application (tâche T14).
 *
 * <p>Le rôle n'est pas pris dans le corps de la demande mais <b>dans le jeton</b> : sinon
 * n'importe qui pourrait se dire trésorier pour obtenir la description des écrans du bureau. Ce
 * n'est pas une fuite grave — ces écrans restent fermés par la sécurité — mais l'assistant doit
 * dire la vérité sur ce que la personne peut faire.</p>
 */
@RestController
@RequestMapping(Routes.ASSISTANT)
@CrossOrigin(origins = "*")
public class AssistantController {

    private final AssistantService assistant;
    private final CurrentAccount currentAccount;

    public AssistantController(AssistantService assistant, CurrentAccount currentAccount) {
        this.assistant = assistant;
        this.currentAccount = currentAccount;
    }

    @PostMapping("/messages")
    public ResponseEntity<Map<String, Object>> repondre(@Valid @RequestBody AssistantMessageRequest request) {
        List<AssistantClient.Tour> conversation = request.getMessages().stream()
                // « membre » et « assistant » côté application ; « user » et « model » côté
                // fournisseur. La traduction se fait ici, pour que le nom du fournisseur ne
                // remonte pas jusqu'à l'écran de discussion.
                .map(message -> new AssistantClient.Tour(
                        "assistant".equalsIgnoreCase(message.getAuteur()) ? "model" : "user",
                        message.getTexte()))
                .toList();

        AssistantClient.Reponse reponse = assistant.repondre(conversation,
                currentAccount.roles().stream().findFirst().orElse("MEMBRE"),
                request.getEcran(), request.getLangue());

        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("texte", reponse.texte());
        corps.put("ecran", reponse.ecran());
        return ResponseEntity.ok(corps);
    }

    /**
     * Ce qu'il faut pour amorcer l'écran de discussion : trois questions suggérées, et la liste
     * des écrans que l'assistant peut désigner — l'application s'en sert pour vérifier qu'elle
     * sait ouvrir tout ce qu'il proposera.
     */
    @GetMapping("/accueil")
    public ResponseEntity<Map<String, Object>> accueil() {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("suggestions", assistant.questionsSuggerees(LocaleContextHolder.getLocale()));
        corps.put("ecrans", assistant.ecransPossibles());
        return ResponseEntity.ok(corps);
    }
}
