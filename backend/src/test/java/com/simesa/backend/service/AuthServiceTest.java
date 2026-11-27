package com.simesa.backend.service;

import com.simesa.backend.dto.LoginRequest;
import com.simesa.backend.dto.LoginResponse;
import com.simesa.backend.dto.SessionResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para AuthService (CH-M01-03, RF-01, RF-05, CH-M01-05), sin contexto Spring.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private CustomerOrderRepository orderRepository;

    @InjectMocks
    private AuthService authService;

    private User admin;

    @BeforeEach
    void setUp() {
        Role role = new Role();
        role.setId(1);
        role.setName("admin");

        admin = new User();
        admin.setId(1);
        admin.setUsername("admin");
        admin.setPasswordHash("hash");
        admin.setFullName("Administrador General");
        admin.setRole(role);
        admin.setIsActive(true);
    }

    @Test
    @DisplayName("RF-01: login con credenciales válidas emite token y usuario")
    void testLoginSuccess() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("admin123", "hash")).thenReturn(true);
        when(jwtService.issue("admin", "admin"))
                .thenReturn(new JwtService.IssuedToken("jwt-token", Instant.now().plusSeconds(3600)));

        LoginResponse response = authService.login(new LoginRequest("admin", "admin123"));

        assertEquals("jwt-token", response.token());
        assertNotNull(response.expiresAt());
        assertEquals("admin", response.user().username());
        assertEquals("Administrador General", response.user().fullName());
        assertEquals("admin", response.user().role());
    }

    @Test
    @DisplayName("RF-01: login con contraseña inválida responde 401")
    void testLoginWrongPassword() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("otra", "hash")).thenReturn(false);

        ApiException error = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest("admin", "otra")));

        assertEquals(401, error.getStatus().value());
        assertEquals("Credenciales inválidas", error.getMessage());
    }

    @Test
    @DisplayName("RF-01: login con usuario inexistente responde 401 sin revelar la cuenta")
    void testLoginUnknownUser() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest("ghost", "loquesea")));

        assertEquals(401, error.getStatus().value());
        assertEquals("Credenciales inválidas", error.getMessage());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    @DisplayName("RF-01: login con usuario inactivo responde 401")
    void testLoginInactiveUser() {
        admin.setIsActive(false);
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("admin123", "hash")).thenReturn(true);

        ApiException error = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest("admin", "admin123")));

        assertEquals(401, error.getStatus().value());
        assertEquals("Credenciales inválidas", error.getMessage());
        verifyNoInteractions(jwtService);
    }

    @Test
    @DisplayName("RF-05: session devuelve usuario y comandas abiertas")
    void testSessionSuccess() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(orderRepository.countByUserIdAndStatusIn(1, List.of(OrderStatus.OPEN, OrderStatus.SENT)))
                .thenReturn(3L);

        SessionResponse response = authService.session("admin");

        assertEquals("admin", response.user().username());
        assertEquals("Administrador General", response.user().fullName());
        assertEquals(3L, response.openOrders());
    }

    @Test
    @DisplayName("RF-05: session con usuario del token inexistente responde 401")
    void testSessionUnknownUser() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> authService.session("ghost"));

        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        assertEquals("Sesión inválida", error.getMessage());
        verifyNoInteractions(orderRepository);
    }

    @Test
    @DisplayName("CH-M01-05: logout sin comandas abiertas confirma cierre")
    void testLogoutWithoutOpenOrders() {
        when(orderRepository.countByUserIdAndStatusIn(1, List.of(OrderStatus.OPEN, OrderStatus.SENT)))
                .thenReturn(0L);

        assertEquals("Sesión cerrada correctamente", authService.logout(1).message());
    }

    @Test
    @DisplayName("CH-M01-05: logout con comandas abiertas responde 409")
    void testLogoutWithOpenOrders() {
        when(orderRepository.countByUserIdAndStatusIn(1, List.of(OrderStatus.OPEN, OrderStatus.SENT)))
                .thenReturn(2L);

        ApiException error = assertThrows(ApiException.class, () -> authService.logout(1));

        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("2 comandas abiertas"));
    }
}
