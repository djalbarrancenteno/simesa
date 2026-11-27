package com.simesa.backend.service;

import com.simesa.backend.dto.AuthUserResponse;
import com.simesa.backend.dto.LoginRequest;
import com.simesa.backend.dto.LoginResponse;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SessionResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.ComandaRepository;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

/**
 * Servicio de autenticación (CH-M01-03, RF-01, RF-05, CH-M01-05).
 *
 * <ul>
 *   <li>{@code login}: verifica la contraseña contra {@code users.password_hash} (bcrypt)
 *       y emite un JWT con expiración de 12 horas. Rechaza con 401 si las credenciales
 *       son inválidas o el usuario está inactivo, con un mensaje genérico que no revela
 *       la existencia de la cuenta (RF-01, §4.1.5 de la especificación).</li>
 *   <li>{@code session}: devuelve el usuario y la cantidad de comandas con estado
 *       {@code Abierta} o {@code Enviada} a su cargo (RF-05).</li>
 *   <li>{@code logout}: <b>nuevo</b> valida que el usuario no tenga commandas abiertas/pendientes
 *       antes de cerrar la sesión (CH-M01-05). Si hay commandas abiertas, lanza excepcion 409.</li>
 *   <li>{@code canUserLogout}: método auxiliar que verifica si el usuario puede cerrar sesión
 *       (sin commandas abiertas).</li>
 * </ul>
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ComandaRepository comandaRepository;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       ComandaRepository comandaRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.comandaRepository = comandaRepository;
    }

    /**
     * Autentica al usuario y emite el token JWT.
     *
     * @throws ApiException 401 si las credenciales son inválidas o el usuario está inactivo
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.username()).orElse(null);

        // Mensaje único e indistinto: no revela si la cuenta existe o si está inactiva.
        boolean invalidCredentials = user == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash());
        if (invalidCredentials) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
        }
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
        }

        JwtService.IssuedToken issued = jwtService.issue(user.getUsername(), user.getRole().getName());
        return new LoginResponse(
                issued.token(),
                issued.expiresAt().toString(),
                AuthUserResponse.from(user));
    }

    /**
     * Estado de la sesión: usuario autenticado + cantidad de comandas abiertas (RF-05).
     * Una comanda cuenta como abierta si su estado es {@code Abierta} o {@code Enviada}.
     *
     * @param username nombre de usuario extraído del token JWT
     * @throws ApiException 401 si el usuario del token ya no existe
     */
    @Transactional(readOnly = true)
    public SessionResponse session(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sesión inválida"));

        long openOrders =
                comandaRepository.findByMesoneroIdUsuarioAndEstadoComanda(user.getId(), "Abierta").size()
                + comandaRepository.findByMesoneroIdUsuarioAndEstadoComanda(user.getId(), "Enviada").size();

        return new SessionResponse(AuthUserResponse.from(user), openOrders);
    }

    /**
     * Verifica si el usuario puede cerrar sesión (CH-M01-05).
     * Impide el cierre si el usuario tiene commandas abiertas (Abierta o Enviada).
     *
     * @param userId identificador del usuario
     * @return true si puede logout (sin commandas abiertas)
     * @throws ApiException 409 si tiene commandas abiertas
     */
    @Transactional(readOnly = true)
    public boolean canUserLogout(Integer userId) {
        long openOrders = comandaRepository.countByMesoneroIdUsuarioAndEstadoComandaIn(userId,
                java.util.List.of("Abierta", "Enviada"));
        if (openOrders > 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "No se puede cerrar sesión: el usuario tiene " + openOrders + " comandas abientes/Enviada(s)");
        }
        return true;
    }

    /**
     * Cierre de sesión explícito (CH-M01-05). La API es estadoless: el cliente elimina
     * el token; aquí se confirma la operación validando primero que no hay commandas abiertas.
     *
     * @throws ApiException 409 si el usuario tiene commandas abiertas pendientes
     */
    @Transactional
    public MessageResponse logout(Integer userId) {
        // Validar que no hay commandas abiertas antes de permitir el logout
        canUserLogout(userId);
        // En arquitectura estadoless, el servidor no invalida el token;
        // el cliente es responsable de eliminarlo. Confirmamos la operación.
        return new MessageResponse("Sesión cerrada correctamente");
    }
}