package com.traceback.traceback.controller;

import com.traceback.traceback.dto.AuthResponse;
import com.traceback.traceback.dto.GoogleAuthRequest;
import com.traceback.traceback.dto.LoginRequest;
import com.traceback.traceback.dto.RegisterRequest;
import com.traceback.traceback.service.AuthService;
import com.traceback.traceback.service.GoogleAuthService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final GoogleAuthService googleAuthService;

    public AuthController(AuthService authService, GoogleAuthService googleAuthService) {
        this.authService = authService;
        this.googleAuthService = googleAuthService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request
    ) {

        AuthResponse response = authService.register(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request
    ) {

        AuthResponse response = authService.login(request);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/config")
    public ResponseEntity<Map<String, Object>> authConfig() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("googleEnabled", googleAuthService.isGoogleConfigured());
        body.put("googleClientId", googleAuthService.getGoogleClientId());
        return ResponseEntity.ok(body);
    }

    @PostMapping("/google")
    public ResponseEntity<AuthResponse> loginWithGoogle(
            @Valid @RequestBody GoogleAuthRequest request
    ) {
        return ResponseEntity.ok(authService.loginWithGoogle(request.getIdToken()));
    }
}