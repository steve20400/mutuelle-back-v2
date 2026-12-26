package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.dto.SimulationHorlogeRequest;
import com.mutuelle.api.service.SimulationClock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping(Routes.SIMULATION)
@CrossOrigin(origins = "*")
public class SimulationController {

    @Autowired
    private SimulationClock simulationClock;

    @Autowired
    private Messages messages;

    @GetMapping("/horloge")
    public ResponseEntity<Map<String, Object>> obtenirHorloge() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("simulee", simulationClock.isSimulee());
        body.put("dateActuelle", simulationClock.now().toString());
        body.put("dateSysteme", LocalDateTime.now().toString());
        return ResponseEntity.ok(body);
    }

    @PostMapping("/horloge")
    public ResponseEntity<?> definirHorloge(@RequestBody SimulationHorlogeRequest request) {
        if (request == null || request.getDate() == null || request.getDate().isBlank()) {
            throw new BusinessException(ErrorCode.MALFORMED_REQUEST);
        }
        LocalDateTime parsed;
        try {
            parsed = LocalDateTime.parse(request.getDate().trim());
        } catch (DateTimeParseException e) {
            // Une date illisible est une demande mal formée, pas une erreur de serveur.
            throw new BusinessException(ErrorCode.MALFORMED_REQUEST);
        }
        simulationClock.setDateSimulee(parsed);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", messages.text("success.clockSimulated"));
        body.put("simulee", true);
        body.put("dateActuelle", simulationClock.now().toString());
        return ResponseEntity.ok(body);
    }

    @DeleteMapping("/horloge")
    public ResponseEntity<?> reinitialiserHorloge() {
        simulationClock.reset();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", messages.text("success.clockRestored"));
        body.put("simulee", false);
        body.put("dateActuelle", simulationClock.now().toString());
        return ResponseEntity.ok(body);
    }
}
