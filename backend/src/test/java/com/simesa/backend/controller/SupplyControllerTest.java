package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SupplyRequest;
import com.simesa.backend.dto.SupplyResponse;
import com.simesa.backend.service.SupplyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas de integración para SupplyController (CH-M02-06).
 */
@ExtendWith(MockitoExtension.class)
class SupplyControllerTest {

    @Mock
    private SupplyService supplyService;

    @InjectMocks
    private SupplyController supplyController;

    private SupplyRequest supplyRequest;
    private SupplyResponse supplyResponse;

    @BeforeEach
    void setUp() {
        // SupplyRequest record requiere: code, name, unitBase, unitPurchase,
        // conversionFactor, unitCost, stockCurrent, minStock, isActive
        supplyRequest = new SupplyRequest("INS-001", "Pechuga de Pollo", "g", "kg",
                BigDecimal.valueOf(1000), BigDecimal.valueOf(5.00), BigDecimal.valueOf(500),
                BigDecimal.valueOf(100), true);

        // SupplyResponse record requiere: id, code, name, unitBase, unitPurchase,
        // conversionFactor, unitCost, stockCurrent, minStock, isActive
        supplyResponse = new SupplyResponse(1, "INS-001", "Pechuga de Pollo", "g", "kg",
                BigDecimal.valueOf(1000), BigDecimal.valueOf(5.00), BigDecimal.valueOf(500),
                BigDecimal.valueOf(100), true);
    }

    @Test
    @DisplayName("CH-M02-06: Listar insumos")
    void testListSupplies() {
        when(supplyService.listSupplies(Boolean.FALSE, Boolean.TRUE))
                .thenReturn(java.util.Collections.singletonList(supplyResponse));

        List<SupplyResponse> result = supplyController.listSupplies(Boolean.FALSE, Boolean.TRUE);

        assertFalse(result.isEmpty());
        assertEquals("Pechuga de Pollo", result.get(0).name());
        verify(supplyService).listSupplies(Boolean.FALSE, Boolean.TRUE);
    }

    @Test
    @DisplayName("CH-M02-06: Listar insumos con stock bajo")
    void testListSuppliesLowStock() {
        when(supplyService.listSupplies(Boolean.TRUE, Boolean.FALSE))
                .thenReturn(java.util.Collections.singletonList(supplyResponse));

        List<SupplyResponse> result = supplyController.listSupplies(Boolean.TRUE, Boolean.FALSE);

        assertFalse(result.isEmpty());
        verify(supplyService).listSupplies(Boolean.TRUE, Boolean.FALSE);
    }

    @Test
    @DisplayName("CH-M02-06: Crear insumo")
    void testCreateSupply() {
        when(supplyService.createSupply(supplyRequest)).thenReturn(supplyResponse);

        SupplyResponse result = supplyController.createSupply(supplyRequest);

        assertNotNull(result);
        assertEquals("INS-001", result.code());
        verify(supplyService).createSupply(supplyRequest);
    }

    @Test
    @DisplayName("CH-M02-06: Actualizar insumo")
    void testUpdateSupply() {
        when(supplyService.updateSupply(1, supplyRequest)).thenReturn(supplyResponse);

        SupplyResponse result = supplyController.updateSupply(1, supplyRequest);

        assertNotNull(result);
        assertEquals("INS-001", result.code());
        verify(supplyService).updateSupply(1, supplyRequest);
    }

    @Test
    @DisplayName("CH-M02-06: Desactivar insumo")
    void testDeactivateSupply() {
        when(supplyService.deactivateSupply(1))
                .thenReturn(new MessageResponse("Insumo desactivado correctamente"));

        MessageResponse result = supplyController.deactivateSupply(1);

        assertNotNull(result);
        assertTrue(result.message().contains("desactivado"));
        verify(supplyService).deactivateSupply(1);
    }

    @Test
    @DisplayName("CH-M02-06: Obtener insumo por id")
    void testGetSupply() {
        when(supplyService.getSupply(1)).thenReturn(supplyResponse);

        SupplyResponse result = supplyController.getSupply(1);

        assertNotNull(result);
        assertEquals("INS-001", result.code());
        verify(supplyService).getSupply(1);
    }
}
