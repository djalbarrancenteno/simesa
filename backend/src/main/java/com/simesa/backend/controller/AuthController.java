package com.simesa.backend.controller;

import com.simesa.backend.dto.AuthUserResponse;
import com.simesa.backend.dto.LoginRequest;
import com.simesa.backend.dto.LoginResponse;
import com.simesa.backend.dto.SessionResponse;
import com.simesa.backend.model.User;
import com.simesa.backend.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * Controlador de autenticación (CH-M01-03, RF-01, RF-05).
 * <p>
 * Endpoints:
 * - POST /api/auth/login - login público (sin @PreAuthorize, accesible a todos)
 * - GET /api/auth/session - estado de sesión (requiere autenticación)
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Autentica al usuario y emite token JWT con expiración de 12 horas (CH-M01-03).
     *
     * @throws ApiException 401 si credenciales inválidas o usuario inactivo
     */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Devuelve el estado de la sesión: usuario y cantidad de comandas abiertas (RF-05).
     *
     * @param user autenticado por el JwtAuthenticationFilter
     * @return SessionResponse con datos del usuario y count de commandas
     */
    @GetMapping("/session")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SessionResponse> session(@AuthenticationPrincipal User user) {
        long openOrders = authService.session(user.getUsername()).openOrders();
        return ResponseEntity.ok(new SessionResponse(
                AuthUserResponse.from(user),
                openOrders
        ));
    }
}