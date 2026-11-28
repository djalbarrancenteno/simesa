package com.simesa.backend.controller;

import com.simesa.backend.dto.LoginRequest;
import com.simesa.backend.dto.LoginResponse;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SessionResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.SecurityUtils;
import com.simesa.backend.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Controlador de autenticación (CH-M01-03, RF-01, RF-05).
 * <p>
 * Endpoints:
 * - POST /api/auth/login - login público (sin @PreAuthorize, accesible a todos)
 * - GET /api/auth/session - estado de sesión (requiere autenticación)
 * - POST /api/auth/logout - cierre explícito con validación RF-05 (requiere autenticación)
 * <p>
 * Corrección del principal de sesión (hallazgo de la FASE 2 del Módulo 3):
 * {@code JwtAuthenticationFilter} establece el principal del {@code SecurityContext}
 * como el {@code String username} extraído del token (no como entidad {@code User}),
 * por lo que {@code @AuthenticationPrincipal User} nunca resolvía y el endpoint
 * respondía 401 con tokens válidos. El usuario se resuelve ahora desde
 * {@code Authentication#getName()} + {@code UserRepository.findByUsername(...)}
 * (igual que los servicios de M3), vía {@code AuthService.session(username)}.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UserRepository userRepository;

    public AuthController(AuthService authService, UserRepository userRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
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
     * @param authentication autenticación establecida por el JwtAuthenticationFilter:
     *                       su principal es el username (String) extraído del token.
     * @return SessionResponse con datos del usuario y count de comandas abiertas
     * @throws ApiException 401 si no hay autenticación o el usuario del token ya no existe
     */
    @GetMapping("/session")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SessionResponse> session(Authentication authentication) {
        String username = authentication != null ? authentication.getName() : null;
        if (username == null || username.isBlank()) {
            throw ApiException.unauthorized("No autenticado: token ausente, inválido o expirado");
        }
        return ResponseEntity.ok(authService.session(username));
    }

    /**
     * Cierre de sesión explícito (CH-M01-05, RF-05). Resuelve el usuario del token
     * (patrón {@code SecurityUtils} de M3+) y delega en {@code AuthService.logout},
     * que bloquea con 409 si el usuario tiene comandas abiertas o enviadas (M3 §8.1),
     * comandas {@code PREBILL} «en proceso de cobro sin concluir» bajo su custodia
     * (RF-05 literal) o un turno de caja abierto sin cerrar (cierre formal previo).
     * Respuesta 200 {@code {"message": "Sesión cerrada correctamente"}} (el cliente
     * elimina el token localmente; el JWT caduca a las 12 h).
     */
    @PostMapping("/logout")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<MessageResponse> logout() {
        Integer userId = SecurityUtils.getCurrentUserId(userRepository);
        return ResponseEntity.ok(authService.logout(userId));
    }
}
