package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.dto.LoginRequest;
import com.mutuelle.api.dto.LoginResponse;
import com.mutuelle.api.dto.RefreshTokenRequest;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.service.CaptchaGuard;
import com.mutuelle.api.service.JwtService;
import com.mutuelle.api.service.MembreService;
import com.mutuelle.api.service.PosteService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping(Routes.AUTH)
@CrossOrigin(origins = "*")
public class AuthController {

    @Autowired
    private MembreService membreService;

    @Autowired
    private PosteService posteService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private Messages messages;

    @Autowired
    private CaptchaGuard captchaGuard;

    @PostMapping("/login-membre")
    public ResponseEntity<LoginResponse> loginMembre(@Valid @RequestBody LoginRequest request,
                                                    HttpServletRequest httpRequest) {
        captchaGuard.beforeMemberLogin(request.getLogin(), request.getCaptchaToken(), httpRequest);
        Optional<Membre> membreOpt = membreService.loginMembre(request.getLogin(), request.getPassword());
        if (membreOpt.isPresent()) {
            JwtService.TokenPair tokens = jwtService.forMember(membreOpt.get());
            return ResponseEntity.ok(LoginResponse.builder()
                    .success(true)
                    .message(messages.text("success.login.member"))
                    .data(membreOpt.get())
                    .token(tokens.accessToken())
                    .refreshToken(tokens.refreshToken())
                    .build());
        }
        throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
    }

    @PostMapping("/login-administration")
    public ResponseEntity<LoginResponse> loginAdministration(@Valid @RequestBody LoginRequest request,
                                                             HttpServletRequest httpRequest) {
        captchaGuard.beforeBoardLogin(request.getLogin(), request.getCaptchaToken(), httpRequest);
        Optional<Poste> posteOpt = posteService.loginAdministration(request.getLogin(), request.getPassword());
        if (posteOpt.isPresent()) {
            JwtService.TokenPair tokens = jwtService.forPosition(posteOpt.get());
            return ResponseEntity.ok(LoginResponse.builder()
                    .success(true)
                    .message(messages.text("success.login.board",
                            Map.of("position", messages.position(posteOpt.get().getIntitule()))))
                    .data(posteOpt.get())
                    .token(tokens.accessToken())
                    .refreshToken(tokens.refreshToken())
                    .build());
        }
        throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return jwtService.refresh(request.getRefreshToken())
                .map(tokens -> ResponseEntity.ok(LoginResponse.builder()
                        .success(true)
                        .message(messages.text("success.tokensRenewed"))
                        .token(tokens.accessToken())
                        .refreshToken(tokens.refreshToken())
                        .build()))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
    }
}
