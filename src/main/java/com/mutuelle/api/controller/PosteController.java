package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.entity.IntitulePoste;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.service.PosteService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(Routes.POSITIONS)
@CrossOrigin(origins = "*")
public class PosteController {

    @Autowired
    private PosteService posteService;

    @GetMapping
    public ResponseEntity<List<Poste>> getAllPostes() {
        return ResponseEntity.ok(posteService.getAllPostes());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Poste> getPosteById(@PathVariable String id) {
        return posteService.getPosteById(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new BusinessException(ErrorCode.POSITION_NOT_FOUND));
    }

    @GetMapping("/occupant/{intitule}")
    public ResponseEntity<Membre> getMembreOccupantPoste(@PathVariable String intitule) {
        IntitulePoste intituleEnum;
        try {
            intituleEnum = IntitulePoste.valueOf(intitule.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.MALFORMED_REQUEST);
        }
        return posteService.getMembreOccupantPoste(intituleEnum)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new BusinessException(ErrorCode.POSITION_VACANT));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updatePoste(@PathVariable String id, @Valid @RequestBody Poste poste) {
        Poste updated = posteService.updatePoste(id, poste);
        return ResponseEntity.ok(updated);
    }

}
