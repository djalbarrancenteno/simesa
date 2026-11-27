package com.simesa.backend.controller;

import com.simesa.backend.dto.AuthUserResponse;
import com.simesa.backend.dto.SessionResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.AuthService;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para AuthController (CH-M01-03, RF-05), sin MockMvc.
 * <p>
 * Cubren la corrección del principal de sesión: el JwtAuthenticationFilter fija
 * el principal como String username, por lo que el controlador resuelve el
 * usuario desde Authentication#getName() (no desde @AuthenticationPrincipal User).
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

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
}
