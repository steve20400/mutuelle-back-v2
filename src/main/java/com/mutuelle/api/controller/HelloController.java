package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping(Routes.API)
@CrossOrigin(origins = "*")
public class HelloController {

    /** Version de pom.xml, recopiée dans application.properties à la compilation (filtrage Maven). */
    private final String version;

    public HelloController(@Value("${app.version:inconnue}") String version) {
        this.version = version;
    }

    /** Sonde de santé : répond dès que le serveur est prêt, avec la version déployée. */
    @GetMapping("/hello")
    public Map<String, String> sayHello() {
        Map<String, String> response = new HashMap<>();
        // Sonde de disponibilité, jamais affichée : l'application mobile l'appelle pour
        // réveiller le serveur et choisir son adresse. Ce texte n'a donc pas sa place dans
        // le catalogue des messages (tâche T1), qui ne contient que ce que des membres lisent.
        response.put("message", "Hello from Mutuelle Spring Boot API!");
        response.put("status", "success");
        response.put("version", version);
        return response;
    }
}
