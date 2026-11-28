package com.simesa.backend.controller;

import com.simesa.backend.dto.AuthUserResponse;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SessionResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.AuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para AuthController (CH-M01-03, RF-05), sin MockMvc.
 * <p>
 * Cubren la corrección del principal de sesión: el JwtAuthenticationFilter fija
 * el principal como String username, por lo que el controlador resuelve el
 * usuario desde Authentication#getName() (no desde @AuthenticationPrincipal User).
 * <p>
 * (RF-05, 27-11-2026) Se añade la cobertura del endpoint POST /api/auth/logout:
 * 200 permitido y 409 bloqueado cuando AuthService.canUserLogout rechaza
 * (comandas abiertas, por cobrar o turno de caja abierto).
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuthController authController;

    @Mock
    private Authentication authentication;

    private SessionResponse sessionResponse;

    @BeforeEach
    void setUp() {
        sessionResponse = new SessionResponse(
                new AuthUserResponse(1, "admin", "Administrador General", "admin"),
                2L);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("RF-05: session con token válido responde 200 con datos de sesión")
    void testSessionWithValidToken() {
        when(authentication.getName()).thenReturn("admin");
        when(authService.session("admin")).thenReturn(sessionResponse);

        ResponseEntity<SessionResponse> entity = authController.session(authentication);

        assertEquals(200, entity.getStatusCode().value());
        assertNotNull(entity.getBody());
        assertEquals("admin", entity.getBody().user().username());
        assertEquals("Administrador General", entity.getBody().user().fullName());
        assertEquals(2L, entity.getBody().openOrders());
        verify(authService).session("admin");
    }

    @Test
    @DisplayName("RF-05: session sin autenticación responde 401")
    void testSessionWithoutAuthentication() {
        ApiException error = assertThrows(ApiException.class,
                () -> authController.session(null));

        assertEquals(401, error.getStatus().value());
        verifyNoInteractions(authService);
    }

    @Test
    @DisplayName("RF-05: session con username en blanco responde 401")
    void testSessionWithBlankUsername() {
        when(authentication.getName()).thenReturn("   ");

        ApiException error = assertThrows(ApiException.class,
                () -> authController.session(authentication));

        assertEquals(401, error.getStatus().value());
        verifyNoInteractions(authService);
    }

    @Test
    @DisplayName("RF-05: session con usuario del token inexistente propaga 401 del servicio")
    void testSessionUnknownUserPropagatesUnauthorized() {
        when(authentication.getName()).thenReturn("ghost");
        when(authService.session("ghost"))
                .thenThrow(new ApiException(HttpStatus.UNAUTHORIZED, "Sesión inválida"));

        ApiException error = assertThrows(ApiException.class,
                () -> authController.session(authentication));

        assertEquals(401, error.getStatus().value());
        assertEquals("Sesión inválida", error.getMessage());
    }

    /** Fija en el SecurityContext al usuario del token y resuelve su id vía el repositorio. */
    private void setAuthenticatedUser(String username, Integer userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, "n/a", List.of()));
        User user = new User();
        user.setId(userId);
        when(userRepository.findByUsername(username)).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("RF-05: logout permitido responde 200 con mensaje de confirmación")
    void testLogoutAllowed() {
        setAuthenticatedUser("mesonero", 7);
        when(authService.logout(7)).thenReturn(new MessageResponse("Sesión cerrada correctamente"));

        ResponseEntity<MessageResponse> entity = authController.logout();

        assertEquals(200, entity.getStatusCode().value());
        assertNotNull(entity.getBody());
        assertEquals("Sesión cerrada correctamente", entity.getBody().message());
        verify(authService).logout(7);
    }

    @Test
    @DisplayName("RF-05: logout bloqueado propaga el 409 del servicio (comandas/turno)")
    void testLogoutBlockedPropagatesConflict() {
        setAuthenticatedUser("cajero", 9);
        when(authService.logout(9))
                .thenThrow(new ApiException(HttpStatus.CONFLICT,
                        "No se puede cerrar sesión: el usuario tiene un turno de caja abierto sin cerrar"));

        ApiException error = assertThrows(ApiException.class, () -> authController.logout());

        assertEquals(409, error.getStatus().value());
        assertEquals("No se puede cerrar sesión: el usuario tiene un turno de caja abierto sin cerrar",
                error.getMessage());
        verify(authService).logout(9);
    }

    @Test
    @DisplayName("RF-05: logout con usuario del token inexistente propaga 404 de SecurityUtils")
    void testLogoutUnknownUserPropagatesNotFound() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ghost", "n/a", List.of()));
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> authController.logout());

        assertEquals(404, error.getStatus().value());
        verifyNoInteractions(authService);
    }
}