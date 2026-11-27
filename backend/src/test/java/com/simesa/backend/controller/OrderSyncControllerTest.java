package com.simesa.backend.controller;

import com.simesa.backend.dto.OrderSyncOrder;
import com.simesa.backend.dto.OrderSyncRequest;
import com.simesa.backend.dto.OrderSyncResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.OrderSyncService;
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

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para OrderSyncController (CH-M03-08), sin MockMvc.
 */
@ExtendWith(MockitoExtension.class)
class OrderSyncControllerTest {

    @Mock
    private OrderSyncService orderSyncService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OrderSyncController orderSyncController;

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
                new UsernamePasswordAuthenticationToken("mesonero1", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_waiter"))));
        when(userRepository.findByUsername("mesonero1")).thenReturn(Optional.of(user));
    }

    private static OrderSyncRequest sampleRequest() {
        OrderSyncOrder payload = new OrderSyncOrder(UUID.randomUUID(), 10, 5, 2, "Cliente", null,
                OrderStatus.OPEN, OffsetDateTime.now(ZoneOffset.UTC), null);
        return new OrderSyncRequest("dev-01", List.of(payload));
    }

    @Test
    @DisplayName("CH-M03-08: Sincronizar lote responde 200")
    void testSyncOk() {
        authenticate();
        OrderSyncRequest request = sampleRequest();
        OrderSyncResponse response = new OrderSyncResponse(List.of("uuid"), List.of(), List.of(), List.of());
        when(orderSyncService.sync(request, 5, "waiter")).thenReturn(response);

        ResponseEntity<OrderSyncResponse> entity = orderSyncController.sync(request);

        assertEquals(200, entity.getStatusCode().value());
        assertSame(response, entity.getBody());
        verify(orderSyncService).sync(request, 5, "waiter");
    }

    @Test
    @DisplayName("CH-M03-08: Sin sesion responde 401 y no consulta el servicio")
    void testSyncWithoutSession() {
        ApiException ex = assertThrows(ApiException.class, () -> orderSyncController.sync(sampleRequest()));
        assertTrue(ex.getMessage().contains("Sesión inválida"));
        verifyNoInteractions(orderSyncService);
    }
}
