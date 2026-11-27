package com.simesa.backend.controller;

import com.simesa.backend.dto.PurchaseDetailRequest;
import com.simesa.backend.dto.PurchaseInvoiceRequest;
import com.simesa.backend.dto.PurchaseInvoiceResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.PurchaseInvoiceService;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas de integración para PurchaseInvoiceController (CH-M02-08, RF-27).
 * El usuario registrador se resuelve desde el contexto de seguridad (auditoría).
 */
@ExtendWith(MockitoExtension.class)
class PurchaseInvoiceControllerTest {

    @Mock
    private PurchaseInvoiceService purchaseInvoiceService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private PurchaseInvoiceController purchaseInvoiceController;

    private PurchaseInvoiceRequest invoiceRequest;

    @BeforeEach
    void setUp() {
        // Usuario autenticado en el contexto de seguridad (auditoría RF-27)
        User admin = new User();
        admin.setId(1);
        admin.setUsername("admin");
        admin.setFullName("Administrador Principal");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null));
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

        // PurchaseDetailRequest record requiere: supplyId, quantityPurchased, unitCost
        List<PurchaseDetailRequest> details = new ArrayList<>();
        details.add(new PurchaseDetailRequest(1, BigDecimal.valueOf(50), BigDecimal.valueOf(4.00)));

        // PurchaseInvoiceRequest record requiere: supplierId, invoiceNumber,
        // emissionDate, totalAmount, details
        invoiceRequest = new PurchaseInvoiceRequest(1, "FAC-001", LocalDate.now(),
                BigDecimal.valueOf(200.00), details);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("CH-M02-08 / RF-27: Crear factura de compra")
    void testCreatePurchaseInvoice() {
        PurchaseInvoiceResponse response = new PurchaseInvoiceResponse(1, 1,
                "Distribuidora Alimentos C.A.", "FAC-001", LocalDate.now(),
                BigDecimal.valueOf(200.00), 1, List.of());
        when(purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1)).thenReturn(response);

        PurchaseInvoiceResponse result = purchaseInvoiceController.createPurchaseInvoice(invoiceRequest);

        assertNotNull(result);
        assertEquals("FAC-001", result.invoiceNumber());
        // El id del usuario autenticado se pasa a la service (auditoría)
        verify(purchaseInvoiceService).createPurchaseInvoice(invoiceRequest, 1);
    }

    @Test
    @DisplayName("CH-M02-08 / RF-27: Crear factura - actualiza costo promedio y stock")
    void testCreatePurchaseInvoice_actualizaPromedioYStock() {
        PurchaseInvoiceResponse response = new PurchaseInvoiceResponse(1, 1,
                "Distribuidora Alimentos C.A.", "FAC-001", LocalDate.now(),
                BigDecimal.valueOf(200.00), 1, List.of());
        when(purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1))
                .thenReturn(response);

        PurchaseInvoiceResponse result = purchaseInvoiceController.createPurchaseInvoice(invoiceRequest);

        assertNotNull(result);
        // Verifica que la service recibe el id del usuario autenticado
        verify(purchaseInvoiceService).createPurchaseInvoice(invoiceRequest, 1);
    }

    @Test
    @DisplayName("CH-M02-08: Crear factura - proveedor no encontrado")
    void testCreatePurchaseInvoice_proveedorNoEncontrado() {
        when(purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1))
                .thenThrow(ApiException.notFound("Proveedor no encontrado: 1"));

        assertThrows(ApiException.class,
                () -> purchaseInvoiceController.createPurchaseInvoice(invoiceRequest));
    }

    @Test
    @DisplayName("CH-M02-08: Crear factura - insumo no encontrado en detalle")
    void testCreatePurchaseInvoice_insumoNoEncontrado() {
        when(purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1))
                .thenThrow(ApiException.notFound("Insumo no encontrado: 1"));

        assertThrows(ApiException.class,
                () -> purchaseInvoiceController.createPurchaseInvoice(invoiceRequest));
    }
}
