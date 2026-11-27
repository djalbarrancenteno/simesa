package com.simesa.backend.controller;

import com.simesa.backend.dto.PrebillResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.InvoiceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para PrebillController (§9.4), sin MockMvc: 201 nueva precuenta /
 * 200 idempotente; propagación de RN-01.
 */
@ExtendWith(MockitoExtension.class)
class PrebillControllerTest {

    @Mock
    private InvoiceService invoiceService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private PrebillController prebillController;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(5);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("cajero", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_cashier"))));
        when(userRepository.findByUsername("cajero")).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("Precuenta nueva (OPEN/SENT→PREBILL) responde 201")
    void testPrebillCreatedReturns201() {
        authenticate();
        PrebillResponse response = new PrebillResponse(47, "M-03", 2, null, null,
                List.of(), null, null, null, null, null, null, null, null, null, null, null, null, null);
        when(invoiceService.generatePrebill(47, 5, "cashier"))
                .thenReturn(new InvoiceService.PrebillResult(response, true));

        ResponseEntity<PrebillResponse> entity = prebillController.generatePrebill(47);

        assertEquals(201, entity.getStatusCode().value());
        assertEquals(47, entity.getBody().orderId());
        verify(invoiceService).generatePrebill(47, 5, "cashier");
    }

    @Test
    @DisplayName("Precuenta idempotente (ya PREBILL) responde 200")
    void testPrebillIdempotentReturns200() {
        authenticate();
        PrebillResponse response = new PrebillResponse(47, "M-03", 2, null, null,
                List.of(), null, null, null, null, null, null, null, null, null, null, null, null, null);
        when(invoiceService.generatePrebill(47, 5, "cashier"))
                .thenReturn(new InvoiceService.PrebillResult(response, false));

        ResponseEntity<PrebillResponse> entity = prebillController.generatePrebill(47);

        assertEquals(200, entity.getStatusCode().value());
        verify(invoiceService).generatePrebill(47, 5, "cashier");
    }

    @Test
    @DisplayName("RN-01: propagación del 409 con ítems pendientes")
    void testPrebillRn01Propagated() {
        authenticate();
        when(invoiceService.generatePrebill(47, 5, "cashier"))
                .thenThrow(ApiException.conflict("No se puede generar la precuenta: existen ítems pendientes o en preparación"));

        ApiException ex = assertThrows(ApiException.class, () -> prebillController.generatePrebill(47));

        assertEquals("No se puede generar la precuenta: existen ítems pendientes o en preparación", ex.getMessage());
    }

    @Test
    @DisplayName("Comanda inexistente propaga 404")
    void testPrebillNotFoundPropagated() {
        authenticate();
        when(invoiceService.generatePrebill(99, 5, "cashier"))
                .thenThrow(ApiException.notFound("Comanda no encontrada"));

        ApiException ex = assertThrows(ApiException.class, () -> prebillController.generatePrebill(99));

        assertEquals("Comanda no encontrada", ex.getMessage());
    }

    private static ApiException assertThrows(Class<ApiException> type, java.util.concurrent.Callable<?> callable) {
        try {
            callable.call();
        } catch (ApiException ex) {
            return ex;
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
        throw new AssertionError("Se esperaba ApiException");
    }
}