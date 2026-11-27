package com.simesa.backend.controller;

import com.simesa.backend.dto.InventoryAdjustmentRequest;
import com.simesa.backend.dto.InventoryAdjustmentResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.InventoryAdjustmentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas de integración para InventoryAdjustmentController (CH-M02-10, RF-29).
 * El usuario responsable se resuelve desde el contexto de seguridad (auditoría).
 */
@ExtendWith(MockitoExtension.class)
class InventoryAdjustmentControllerTest {

    @Mock
    private InventoryAdjustmentService adjustmentService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private InventoryAdjustmentController adjustmentController;

    private InventoryAdjustmentRequest adjustmentRequest;

    @BeforeEach
    void setUp() {
        // Usuario autenticado en el contexto de seguridad (auditoría RF-29)
        User admin = new User();
        admin.setId(1);
        admin.setUsername("admin");
        admin.setFullName("Administrador Principal");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null));
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

        // InventoryAdjustmentRequest record requiere:
        // supplyId, userId, adjustmentType, quantity, reason
        adjustmentRequest = new InventoryAdjustmentRequest(1, 1, "positive",
                BigDecimal.valueOf(20), "Conteo fisico");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("CH-M02-10: Registrar ajuste positivo")
    void testCreateAdjustmentPositive() {
        InventoryAdjustmentResponse response = new InventoryAdjustmentResponse(1, 1,
                "Pechuga de Pollo", 1, "Administrador Principal", "positive",
                BigDecimal.valueOf(20), "Conteo fisico");
        when(adjustmentService.createInventoryAdjustment(adjustmentRequest, 1))
                .thenReturn(response);

        InventoryAdjustmentResponse result = adjustmentController.createInventoryAdjustment(adjustmentRequest);

        assertNotNull(result);
        assertEquals("positive", result.adjustmentType());
        // El id del usuario autenticado se pasa a la service (auditoría)
        verify(adjustmentService).createInventoryAdjustment(adjustmentRequest, 1);
    }

    @Test
    @DisplayName("CH-M02-10: Registrar ajuste negativo con stock suficiente")
    void testCreateAdjustmentNegativeSuficiente() {
        InventoryAdjustmentRequest negativo = new InventoryAdjustmentRequest(1, 1, "negative",
                BigDecimal.valueOf(20), "Merma autorizada");
        InventoryAdjustmentResponse response = new InventoryAdjustmentResponse(1, 1,
                "Pechuga de Pollo", 1, "Administrador Principal", "negative",
                BigDecimal.valueOf(20), "Merma autorizada");
        when(adjustmentService.createInventoryAdjustment(negativo, 1)).thenReturn(response);

        InventoryAdjustmentResponse result = adjustmentController.createInventoryAdjustment(negativo);

        assertNotNull(result);
        assertEquals("negative", result.adjustmentType());
        verify(adjustmentService).createInventoryAdjustment(negativo, 1);
    }

    @Test
    @DisplayName("CH-M02-10: Registrar ajuste negativo con stock INSUFICIENTE (400)")
    void testCreateAdjustmentNegativeInsuficiente() {
        InventoryAdjustmentRequest negativo = new InventoryAdjustmentRequest(1, 1, "negative",
                BigDecimal.valueOf(100), "Merma autorizada");
        when(adjustmentService.createInventoryAdjustment(negativo, 1))
                .thenThrow(ApiException.badRequest("Stock insuficiente para la merma"));

        ApiException ex = assertThrows(ApiException.class,
                () -> adjustmentController.createInventoryAdjustment(negativo));

        assertTrue(ex.getMessage().contains("Stock insuficiente"));
    }

    @Test
    @DisplayName("CH-M02-10: Registrar ajuste con tipo inválido")
    void testCreateAdjustmentInvalidType() {
        InventoryAdjustmentRequest invalido = new InventoryAdjustmentRequest(1, 1, "invalid_type",
                BigDecimal.valueOf(20), "Conteo fisico");
        when(adjustmentService.createInventoryAdjustment(invalido, 1))
                .thenThrow(ApiException.badRequest(
                        "Tipo de ajuste invalido: debe ser 'positive' o 'negative'"));

        ApiException ex = assertThrows(ApiException.class,
                () -> adjustmentController.createInventoryAdjustment(invalido));

        assertTrue(ex.getMessage().toLowerCase().contains("tipo de ajuste"));
    }
}
