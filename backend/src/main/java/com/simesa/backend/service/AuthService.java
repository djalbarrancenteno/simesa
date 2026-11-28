package com.simesa.backend.service;

import com.simesa.backend.dto.AuthUserResponse;
import com.simesa.backend.dto.LoginRequest;
import com.simesa.backend.dto.LoginResponse;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SessionResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.repository.CashShiftRepository;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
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
 *   <li>{@code logout}: valida que el usuario pueda cerrar sesión antes de confirmar
 *       (CH-M01-05): 409 si tiene comandas abiertas/enviadas (M3 §8.1), 409 si tiene
 *       comandas {@code PREBILL} sin concluir bajo su custodia (RF-05 «comandas en
 *       proceso de cobro sin concluir») y 409 si tiene un turno de caja abierto sin
 *       cerrar (exigencia del cajero con cierre formal previo, RN-08).</li>
 *   <li>{@code canUserLogout}: método auxiliar que ejecuta las tres guardas.</li>
 * </ul>
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CustomerOrderRepository orderRepository;
    private final CashShiftRepository cashShiftRepository;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       CustomerOrderRepository orderRepository,
                       CashShiftRepository cashShiftRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.orderRepository = orderRepository;
        this.cashShiftRepository = cashShiftRepository;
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
     * Una comanda cuenta como abierta si su estado es {@code OPEN} o {@code SENT}.
     *
     * @param username nombre de usuario extraído del token JWT
     * @throws ApiException 401 si el usuario del token ya no existe
     */
    @Transactional(readOnly = true)
    public SessionResponse session(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sesión inválida"));

        long openOrders = orderRepository.countByUserIdAndStatusIn(user.getId(),
                List.of(OrderStatus.OPEN, OrderStatus.SENT));

        return new SessionResponse(AuthUserResponse.from(user), openOrders);
    }

    /**
     * Verifica si el usuario puede cerrar sesión (CH-M01-05, RF-05). Tres guardas
     * en orden, todas con 409:
     * <ol>
     *   <li>M3 §8.1: comandas {@code OPEN}/{@code SENT} bajo su custodia
     *       («No se puede cerrar sesión: el usuario tiene N comandas abiertas o enviadas»).</li>
     *   <li>RF-05 literal: comandas {@code PREBILL} «en proceso de cobro sin concluir»
     *       bajo su custodia.</li>
     *   <li>Caja (extensión ratificada del acta 27-11-2026, coherente con RN-08 que
     *       trata los turnos sin distinguir rol): turno de caja {@code OPEN} del
     *       usuario — el cajero debe hacer el cierre formal del turno antes de salir.</li>
     * </ol>
     *
     * @param userId identificador del usuario
     * @return true si puede logout
     * @throws ApiException 409 en cualquiera de los tres escenarios bloqueados
     */
    @Transactional(readOnly = true)
    public boolean canUserLogout(Integer userId) {
        long openOrders = orderRepository.countByUserIdAndStatusIn(userId,
                List.of(OrderStatus.OPEN, OrderStatus.SENT));
        if (openOrders > 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "No se puede cerrar sesión: el usuario tiene " + openOrders + " comandas abiertas o enviadas");
        }
        long toBillOrders = orderRepository.countByUserIdAndStatusIn(userId,
                List.of(OrderStatus.PREBILL));
        if (toBillOrders > 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "No se puede cerrar sesión: el usuario tiene " + toBillOrders
                            + " comandas por cobrar sin concluir");
        }
        if (cashShiftRepository.existsByUserIdAndStatus(userId, CashShiftStatus.OPEN)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "No se puede cerrar sesión: el usuario tiene un turno de caja abierto sin cerrar");
        }
        return true;
    }

    /**
     * Cierre de sesión explícito (CH-M01-05, RF-05). La API es estadoless: el cliente elimina
     * el token; aquí se confirma la operación validando primero las guardas de
     * {@link #canUserLogout(Integer)}.
     *
     * @throws ApiException 409 si hay comandas abiertas, por cobrar o turno de caja abierto
     */
    @Transactional
    public MessageResponse logout(Integer userId) {
        // Validar las guardas antes de permitir el logout
        canUserLogout(userId);
        // En arquitectura estadoless, el servidor no invalida el token;
        // el cliente es responsable de eliminarlo. Confirmamos la operación.
        return new MessageResponse("Sesión cerrada correctamente");
    }
}