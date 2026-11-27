package com.simesa.backend.service;

import com.simesa.backend.dto.SupplyRequest;
import com.simesa.backend.dto.SupplyResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Supply;
import com.simesa.backend.repository.SupplyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para SupplyService (CH-M02-06, RF-25).
 */
@ExtendWith(MockitoExtension.class)
class SupplyServiceTest {

    @Mock
    private SupplyRepository supplyRepository;

    @InjectMocks
    private SupplyService supplyService;

    private Supply supply;
    private SupplyRequest supplyRequest;

    @BeforeEach
    void setUp() {
        supply = new Supply();
        supply.setId(1);
        supply.setCode("INS-001");
        supply.setName("Pechuga de Pollo");
        supply.setUnitBase("g");
        supply.setUnitPurchase("kg");
        supply.setConversionFactor(BigDecimal.valueOf(1000));
        supply.setUnitCost(BigDecimal.valueOf(5.00));
        supply.setStockCurrent(BigDecimal.valueOf(500));
        supply.setMinStock(BigDecimal.valueOf(100));
        supply.setIsActive(true);

        // SupplyRequest record requiere: code, name, unitBase, unitPurchase,
        // conversionFactor, unitCost, stockCurrent, minStock, isActive
        supplyRequest = new SupplyRequest("INS-001", "Pechuga de Pollo", "g", "kg",
                BigDecimal.valueOf(1000), BigDecimal.valueOf(5.00), BigDecimal.valueOf(500),
                BigDecimal.valueOf(100), true);
    }

    @Test
    @DisplayName("CH-M02-06: Crear insumo")
    void testCreateSupply() {
        when(supplyRepository.findByCode("INS-001")).thenReturn(null);
        when(supplyRepository.saveAndFlush(any(Supply.class))).thenReturn(supply);

        SupplyResponse response = supplyService.createSupply(supplyRequest);

        assertNotNull(response);
        assertEquals("INS-001", response.code());
        assertEquals("Pechuga de Pollo", response.name());
        verify(supplyRepository).saveAndFlush(any(Supply.class));
    }

    @Test
    @DisplayName("CH-M02-06: Crear insumo - codigo duplicado")
    void testCreateSupplyDuplicateCode() {
        when(supplyRepository.findByCode("INS-001")).thenReturn(supply);

        assertThrows(ApiException.class, () -> supplyService.createSupply(supplyRequest));

        verify(supplyRepository, never()).saveAndFlush(any(Supply.class));
    }

    @Test
    @DisplayName("CH-M02-06: Actualizar insumo")
    void testUpdateSupply() {
        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(supplyRepository.findByCode("INS-001")).thenReturn(supply); // Mismo codigo, mismo id
        when(supplyRepository.save(any(Supply.class))).thenReturn(supply);

        SupplyResponse response = supplyService.updateSupply(1, supplyRequest);

        assertNotNull(response);
        assertEquals("INS-001", response.code());
        verify(supplyRepository).save(any(Supply.class));
    }

    @Test
    @DisplayName("CH-M02-06: Actualizar insumo - codigo duplicado en otro insumo")
    void testUpdateSupplyDuplicateCodeDifferentId() {
        Supply otherSupply = new Supply();
        otherSupply.setId(2);
        otherSupply.setCode("INS-001");

        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(supplyRepository.findByCode("INS-001")).thenReturn(otherSupply);

        assertThrows(ApiException.class, () -> supplyService.updateSupply(1, supplyRequest));

        verify(supplyRepository, never()).save(any(Supply.class));
    }

    @Test
    @DisplayName("CH-M02-06: Desactivar insumo")
    void testDeactivateSupply() {
        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));

        supplyService.deactivateSupply(1);

        ArgumentCaptor<Supply> captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyRepository).save(captor.capture());
        assertEquals(Boolean.FALSE, captor.getValue().getIsActive());
    }

    @Test
    @DisplayName("CH-M02-06: Listar insumos con stock bajo")
    void testListSuppliesLowStock() {
        // stock (50) <= min_stock (100): entra en el filtro de stock bajo
        supply.setStockCurrent(BigDecimal.valueOf(50));
        when(supplyRepository.findAll()).thenReturn(Collections.singletonList(supply));

        List<SupplyResponse> responses = supplyService.listSupplies(Boolean.TRUE, Boolean.TRUE);

        assertFalse(responses.isEmpty());
        assertEquals(1, responses.size());
        assertEquals("INS-001", responses.get(0).code());
    }

    @Test
    @DisplayName("CH-M02-06: Listar insumos activos")
    void testListSuppliesActive() {
        when(supplyRepository.findAll()).thenReturn(Collections.singletonList(supply));

        List<SupplyResponse> responses = supplyService.listSupplies(Boolean.FALSE, Boolean.TRUE);

        assertFalse(responses.isEmpty());
        assertEquals(1, responses.size());
    }
}
