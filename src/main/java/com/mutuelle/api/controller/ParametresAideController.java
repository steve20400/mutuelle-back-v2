package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.dto.LoginResponse;
import com.mutuelle.api.entity.ParametresAide;
import com.mutuelle.api.repository.ParametresAideRepository;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping(Routes.AID_SETTINGS)
@CrossOrigin(origins = "*")
public class ParametresAideController {

    @Autowired
    private ParametresAideRepository repository;

    @Autowired
    private Messages messages;

    @GetMapping
    public ResponseEntity<List<ParametresAide>> list() {
        return ResponseEntity.ok(repository.findAll());
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody ParametresAide body) {
        if (body.getTypeAide() != null) {
            body.setTypeAide(body.getTypeAide().trim().toLowerCase());
        }
        if (repository.findByTypeAide(body.getTypeAide()).isPresent()) {
            throw new BusinessException(ErrorCode.AID_TYPE_ALREADY_USED, "type", body.getTypeAide());
        }
        body.setId(null);
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.save(body));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable String id, @Valid @RequestBody ParametresAide body) {
        Optional<ParametresAide> existingOpt = repository.findById(id);
        if (existingOpt.isEmpty()) {
            throw new BusinessException(ErrorCode.AID_TYPE_NOT_FOUND);
        }
        ParametresAide existing = existingOpt.get();
        String type = body.getTypeAide() != null
                ? body.getTypeAide().trim().toLowerCase()
                : existing.getTypeAide();
        Optional<ParametresAide> sameType = repository.findByTypeAide(type);
        if (sameType.isPresent() && !sameType.get().getId().equals(id)) {
            throw new BusinessException(ErrorCode.AID_TYPE_ALREADY_USED, "type", type);
        }
        existing.setTypeAide(type);
        existing.setMontant(body.getMontant());
        return ResponseEntity.ok(repository.save(existing));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable String id) {
        if (!repository.existsById(id)) {
            throw new BusinessException(ErrorCode.AID_TYPE_NOT_FOUND);
        }
        repository.deleteById(id);
        return ResponseEntity.ok(LoginResponse.builder()
                .success(true)
                .message(messages.text("success.aidTypeDeleted"))
                .build());
    }
}
