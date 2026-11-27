package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SupplierRequest;
import com.simesa.backend.dto.SupplierResponse;
import com.simesa.backend.service.SupplierService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas de integración para SupplierController (CH-M02-07).
 */
@ExtendWith(MockitoExtension.class)
class SupplierControllerTest {

    @Mock
    private SupplierService supplierService;

    @InjectMocks
    private SupplierController supplierController;

    private SupplierRequest supplierRequest;
    private SupplierResponse supplierResponse;

    @BeforeEach
    void setUp() {
        // SupplierRequest record requiere: taxId, name, phone, email, address, isActive
        supplierRequest = new SupplierRequest("J-12345678-9", "Distribuidora Alimentos C.A.",
                "0212-555-1234", "contacto@alimentos.com", "Av. Principal 123", true);

        // SupplierResponse record requiere: id, taxId, name, phone, email, address, isActive
        supplierResponse = new SupplierResponse(1, "J-12345678-9", "Distribuidora Alimentos C.A.",
                "0212-555-1234", "contacto@alimentos.com", "Av. Principal 123", true);
    }

    @Test
    @DisplayName("CH-M02-07: Listar proveedores")
    void testListSuppliers() {
        when(supplierService.listSuppliers(Boolean.TRUE))
                .thenReturn(Collections.singletonList(supplierResponse));

        List<SupplierResponse> result = supplierController.listSuppliers(Boolean.TRUE);

        assertFalse(result.isEmpty());
        assertEquals("Distribuidora Alimentos C.A.", result.get(0).name());
        verify(supplierService).listSuppliers(Boolean.TRUE);
    }

    @Test
    @DisplayName("CH-M02-07: Crear proveedor")
    void testCreateSupplier() {
        when(supplierService.createSupplier(supplierRequest)).thenReturn(supplierResponse);

        SupplierResponse result = supplierController.createSupplier(supplierRequest);

        assertNotNull(result);
        assertEquals("Distribuidora Alimentos C.A.", result.name());
        verify(supplierService).createSupplier(supplierRequest);
    }

    @Test
    @DisplayName("CH-M02-07: Actualizar proveedor")
    void testUpdateSupplier() {
        when(supplierService.updateSupplier(1, supplierRequest)).thenReturn(supplierResponse);

        SupplierResponse result = supplierController.updateSupplier(1, supplierRequest);

        assertNotNull(result);
        assertEquals("Distribuidora Alimentos C.A.", result.name());
        verify(supplierService).updateSupplier(1, supplierRequest);
    }

    @Test
    @DisplayName("CH-M02-07: Desactivar proveedor")
    void testDeactivateSupplier() {
        when(supplierService.deactivateSupplier(1))
                .thenReturn(new MessageResponse("Proveedor desactivado correctamente"));

        MessageResponse result = supplierController.deactivateSupplier(1);

        assertNotNull(result);
        assertTrue(result.message().contains("desactivado"));
        verify(supplierService).deactivateSupplier(1);
    }

    @Test
    @DisplayName("CH-M02-07: Obtener proveedor por id")
    void testGetSupplier() {
        when(supplierService.getSupplier(1)).thenReturn(supplierResponse);

        SupplierResponse result = supplierController.getSupplier(1);

        assertNotNull(result);
        assertEquals("J-12345678-9", result.taxId());
        verify(supplierService).getSupplier(1);
    }
}
