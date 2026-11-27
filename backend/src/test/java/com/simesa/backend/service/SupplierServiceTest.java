package com.simesa.backend.service;

import com.simesa.backend.dto.SupplierRequest;
import com.simesa.backend.dto.SupplierResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Supplier;
import com.simesa.backend.repository.SupplierRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para SupplierService (CH-M02-07, RF-26).
 */
@ExtendWith(MockitoExtension.class)
class SupplierServiceTest {

    @Mock
    private SupplierRepository supplierRepository;

    @InjectMocks
    private SupplierService supplierService;

    private Supplier supplier;
    private SupplierRequest supplierRequest;

    @BeforeEach
    void setUp() {
        supplier = new Supplier();
        supplier.setId(1);
        supplier.setTaxId("J-12345678-9");
        supplier.setName("Distribuidora Alimentos C.A.");
        supplier.setPhone("0212-555-1234");
        supplier.setEmail("contacto@alimentos.com");
        supplier.setAddress("Av. Principal 123");
        supplier.setIsActive(true);

        // SupplierRequest record requiere: taxId, name, phone, email, address, isActive
        supplierRequest = new SupplierRequest("J-12345678-9", "Distribuidora Alimentos C.A.",
                "0212-555-1234", "contacto@alimentos.com", "Av. Principal 123", true);
    }

    @Test
    @DisplayName("CH-M02-07: Crear proveedor")
    void testCreateSupplier() {
        when(supplierRepository.findByTaxId("J-12345678-9")).thenReturn(null);
        when(supplierRepository.saveAndFlush(any(Supplier.class))).thenReturn(supplier);

        SupplierResponse response = supplierService.createSupplier(supplierRequest);

        assertNotNull(response);
        assertEquals("Distribuidora Alimentos C.A.", response.name());
        assertEquals("J-12345678-9", response.taxId());
        verify(supplierRepository).saveAndFlush(any(Supplier.class));
    }

    @Test
    @DisplayName("CH-M02-07: Crear proveedor - RIF duplicado")
    void testCreateSupplierDuplicateRif() {
        when(supplierRepository.findByTaxId("J-12345678-9")).thenReturn(supplier);

        assertThrows(ApiException.class, () -> supplierService.createSupplier(supplierRequest));

        verify(supplierRepository, never()).saveAndFlush(any(Supplier.class));
    }

    @Test
    @DisplayName("CH-M02-07: Actualizar proveedor")
    void testUpdateSupplier() {
        when(supplierRepository.findById(1)).thenReturn(Optional.of(supplier));
        when(supplierRepository.findByTaxId("J-12345678-9")).thenReturn(supplier); // Mismo RIF, mismo id
        when(supplierRepository.save(any(Supplier.class))).thenReturn(supplier);

        SupplierResponse response = supplierService.updateSupplier(1, supplierRequest);

        assertNotNull(response);
        assertEquals("Distribuidora Alimentos C.A.", response.name());
        verify(supplierRepository).save(any(Supplier.class));
    }

    @Test
    @DisplayName("CH-M02-07: Actualizar proveedor - RIF duplicado en otro proveedor")
    void testUpdateSupplierDuplicateRifDifferentId() {
        Supplier otherSupplier = new Supplier();
        otherSupplier.setId(2);
        otherSupplier.setTaxId("J-12345678-9");

        when(supplierRepository.findById(1)).thenReturn(Optional.of(supplier));
        when(supplierRepository.findByTaxId("J-12345678-9")).thenReturn(otherSupplier);

        assertThrows(ApiException.class, () -> supplierService.updateSupplier(1, supplierRequest));

        verify(supplierRepository, never()).save(any(Supplier.class));
    }

    @Test
    @DisplayName("CH-M02-07: Desactivar proveedor")
    void testDeactivateSupplier() {
        when(supplierRepository.findById(1)).thenReturn(Optional.of(supplier));

        supplierService.deactivateSupplier(1);

        ArgumentCaptor<Supplier> captor = ArgumentCaptor.forClass(Supplier.class);
        verify(supplierRepository).save(captor.capture());
        assertEquals(Boolean.FALSE, captor.getValue().getIsActive());
    }

    @Test
    @DisplayName("CH-M02-07: Listar proveedores")
    void testListSuppliers() {
        when(supplierRepository.findAll()).thenReturn(Collections.singletonList(supplier));

        List<SupplierResponse> responses = supplierService.listSuppliers(Boolean.TRUE);

        assertFalse(responses.isEmpty());
        assertEquals(1, responses.size());
        assertEquals("Distribuidora Alimentos C.A.", responses.get(0).name());
        verify(supplierRepository).findAll();
    }
}
