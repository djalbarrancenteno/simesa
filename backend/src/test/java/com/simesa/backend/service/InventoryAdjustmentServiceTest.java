package com.simesa.backend.service;

import com.simesa.backend.dto.InventoryAdjustmentRequest;
import com.simesa.backend.dto.InventoryAdjustmentResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.InventoryAdjustment;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.InventoryAdjustmentRepository;
import com.simesa.backend.repository.SupplyRepository;
import com.simesa.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para InventoryAdjustmentService (CH-M02-10, RF-29).
 */
@ExtendWith(MockitoExtension.class)
class InventoryAdjustmentServiceTest {

    @Mock
    private InventoryAdjustmentRepository adjustmentRepository;

    @Mock
    private SupplyRepository supplyRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private InventoryAdjustmentService adjustmentService;

    private Supply supply;
    private User user;
    private InventoryAdjustmentRequest adjustmentRequest;

    @BeforeEach
    void setUp() {
        supply = new Supply();
        supply.setId(1);
        supply.setName("Pechuga de Pollo");
        supply.setStockCurrent(BigDecimal.valueOf(100));
        supply.setUnitCost(BigDecimal.valueOf(5.00));

        user = new User();
        user.setId(1);
        user.setUsername("admin");
        user.setFullName("Administrador Principal");

        // InventoryAdjustmentRequest record requiere:
        // supplyId, userId, adjustmentType, quantity, reason
        adjustmentRequest = new InventoryAdjustmentRequest(1, 1, "positive",
                BigDecimal.valueOf(20), "Conteo fisico");
    }

    @Test
    @DisplayName("CH-M02-10: Ajuste positivo (adicion de stock)")
    void testCreateAdjustmentPositive() {
        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(adjustmentRepository.saveAndFlush(any(InventoryAdjustment.class)))
                .thenAnswer(invocation -> {
                    InventoryAdjustment adjustment = invocation.getArgument(0);
                    adjustment.setId(1);
                    return adjustment;
                });

        InventoryAdjustmentResponse response =
                adjustmentService.createInventoryAdjustment(adjustmentRequest, 1);

        assertNotNull(response);
        assertEquals("positive", response.adjustmentType());

        ArgumentCaptor<Supply> captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyRepository).save(captor.capture());
        assertEquals(BigDecimal.valueOf(120), captor.getValue().getStockCurrent());
    }

    @Test
    @DisplayName("CH-M02-10: Ajuste negativo con stock suficiente")
    void testCreateAdjustmentNegativeSuficienteStock() {
        supply.setStockCurrent(BigDecimal.valueOf(100));
        InventoryAdjustmentRequest negativo = new InventoryAdjustmentRequest(1, 1, "negative",
                BigDecimal.valueOf(20), "Merma autorizada");

        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(adjustmentRepository.saveAndFlush(any(InventoryAdjustment.class)))
                .thenAnswer(invocation -> {
                    InventoryAdjustment adjustment = invocation.getArgument(0);
                    adjustment.setId(1);
                    return adjustment;
                });

        InventoryAdjustmentResponse response =
                adjustmentService.createInventoryAdjustment(negativo, 1);

        assertNotNull(response);

        ArgumentCaptor<Supply> captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyRepository).save(captor.capture());
        assertEquals(BigDecimal.valueOf(80), captor.getValue().getStockCurrent());
    }

    @Test
    @DisplayName("CH-M02-10: Ajuste negativo con stock INSUFICIENTE (debe lanzar 400)")
    void testCreateAdjustmentNegativeInsuficienteStock() {
        supply.setStockCurrent(BigDecimal.valueOf(50)); // Solo 50, request quiere 100
        InventoryAdjustmentRequest negativo = new InventoryAdjustmentRequest(1, 1, "negative",
                BigDecimal.valueOf(100), "Merma autorizada");

        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(userRepository.findById(1)).thenReturn(Optional.of(user));

        ApiException ex = assertThrows(ApiException.class,
                () -> adjustmentService.createInventoryAdjustment(negativo, 1));

        assertEquals("Stock insuficiente para la merma", ex.getMessage());

        // El stock nunca se modifica si no hay existencias suficientes
        verify(supplyRepository, never()).save(any(Supply.class));
        verify(adjustmentRepository, never()).saveAndFlush(any(InventoryAdjustment.class));
    }

    @Test
    @DisplayName("CH-M02-10: Tipo de ajuste invalido")
    void testCreateAdjustmentInvalidType() {
        InventoryAdjustmentRequest invalido = new InventoryAdjustmentRequest(1, 1, "invalid_type",
                BigDecimal.valueOf(20), "Conteo fisico");

        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(userRepository.findById(1)).thenReturn(Optional.of(user));

        ApiException ex = assertThrows(ApiException.class,
                () -> adjustmentService.createInventoryAdjustment(invalido, 1));

        assertTrue(ex.getMessage().toLowerCase().contains("tipo de ajuste"));
        verify(supplyRepository, never()).save(any(Supply.class));
    }

    @Test
    @DisplayName("CH-M02-10: Registrar user_id y reason en el ajuste")
    void testCreateAdjustmentAuditoria() {
        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(adjustmentRepository.saveAndFlush(any(InventoryAdjustment.class)))
                .thenAnswer(invocation -> {
                    InventoryAdjustment adjustment = invocation.getArgument(0);
                    adjustment.setId(1);
                    return adjustment;
                });

        InventoryAdjustmentResponse response =
                adjustmentService.createInventoryAdjustment(adjustmentRequest, 1);

        assertNotNull(response);

        ArgumentCaptor<InventoryAdjustment> captor =
                ArgumentCaptor.forClass(InventoryAdjustment.class);
        verify(adjustmentRepository).saveAndFlush(captor.capture());
        assertEquals(1, captor.getValue().getUser().getId().intValue());
        assertEquals("Conteo fisico", captor.getValue().getReason());
        assertEquals("positive", captor.getValue().getAdjustmentType());
    }
}
