package com.simesa.backend.service;

import com.simesa.backend.dto.PurchaseDetailRequest;
import com.simesa.backend.dto.PurchaseInvoiceRequest;
import com.simesa.backend.dto.PurchaseInvoiceResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.PurchaseInvoice;
import com.simesa.backend.model.Supplier;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.PurchaseDetailRepository;
import com.simesa.backend.repository.PurchaseInvoiceRepository;
import com.simesa.backend.repository.SupplierRepository;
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
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para PurchaseInvoiceService (CH-M02-08, RF-27).
 * Incluye prueba de costo promedio ponderado.
 */
@ExtendWith(MockitoExtension.class)
class PurchaseInvoiceServiceTest {

    @Mock
    private PurchaseInvoiceRepository purchaseInvoiceRepository;

    @Mock
    private PurchaseDetailRepository purchaseDetailRepository;

    @Mock
    private SupplierRepository supplierRepository;

    @Mock
    private SupplyRepository supplyRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private PurchaseInvoiceService purchaseInvoiceService;

    private Supply supply;
    private Supplier supplier;
    private User user;
    private PurchaseInvoiceRequest invoiceRequest;

    @BeforeEach
    void setUp() {
        supply = new Supply();
        supply.setId(1);
        supply.setName("Pechuga de Pollo");
        supply.setConversionFactor(BigDecimal.valueOf(1));
        supply.setStockCurrent(BigDecimal.valueOf(100));
        supply.setUnitCost(BigDecimal.valueOf(5.00));

        supplier = new Supplier();
        supplier.setId(1);
        supplier.setName("Distribuidora Alimentos C.A.");
        supplier.setTaxId("J-12345678-9");

        user = new User();
        user.setId(1);
        user.setUsername("admin");

        // PurchaseInvoiceRequest record requiere: supplierId, invoiceNumber,
        // emissionDate, totalAmount, details (lista inmutable de detalles)
        List<PurchaseDetailRequest> details = new ArrayList<>();
        details.add(new PurchaseDetailRequest(1, BigDecimal.valueOf(50), BigDecimal.valueOf(4.00)));
        invoiceRequest = new PurchaseInvoiceRequest(1, "FAC-001", LocalDate.now(),
                BigDecimal.valueOf(500.00), details);
    }

    /** Configura los stubs base para un alta de factura exitosa. */
    private void stubAltaExitosa() {
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(supplierRepository.findById(1)).thenReturn(Optional.of(supplier));
        when(purchaseInvoiceRepository.saveAndFlush(any(PurchaseInvoice.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
    }

    @Test
    @DisplayName("CH-M02-08 / RF-27: Crear factura de compra - actualiza costo promedio ponderado")
    void testCreatePurchaseInvoice_actualizaCostoPromedio() {
        stubAltaExitosa();

        PurchaseInvoiceResponse response = purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1);

        assertNotNull(response);
        assertEquals("FAC-001", response.invoiceNumber());

        // Verifica que el insumo se guardo con el nuevo costo promedio y stock
        ArgumentCaptor<Supply> captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyRepository).save(captor.capture());
        Supply guardado = captor.getValue();

        // Fórmula RF-27: (stock*costo + cantidad_base*costo_nuevo) / (stock + cantidad_base)
        // stock=100, costo=5.00, cantidad_base=50*1=50, costo_nuevo=4.00
        BigDecimal expected = BigDecimal.valueOf(100).multiply(BigDecimal.valueOf(5.00))
                .add(BigDecimal.valueOf(50).multiply(BigDecimal.valueOf(4.00)))
                .divide(BigDecimal.valueOf(150), 4, RoundingMode.HALF_UP);
        assertEquals(0, expected.compareTo(guardado.getUnitCost()),
                "Costo promedio ponderado incorrecto");

        // Stock nuevo: 100 + 50 = 150
        assertEquals(BigDecimal.valueOf(150), guardado.getStockCurrent());
    }

    @Test
    @DisplayName("CH-M02-08 / RF-27: Crear factura de compra - actualiza stock")
    void testCreatePurchaseInvoice_actualizaStock() {
        stubAltaExitosa();

        purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1);

        ArgumentCaptor<Supply> captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyRepository).save(captor.capture());

        // Stock actualizado: 100 + 50 = 150
        assertEquals(BigDecimal.valueOf(150), captor.getValue().getStockCurrent());
    }

    @Test
    @DisplayName("CH-M02-08: Crear factura con multiples detalles")
    void testCreatePurchaseInvoice_multipleDetails() {
        // Segundo detalle: 30 unidades a 6.00
        invoiceRequest.details().add(
                new PurchaseDetailRequest(1, BigDecimal.valueOf(30), BigDecimal.valueOf(6.00)));

        stubAltaExitosa();

        PurchaseInvoiceResponse response = purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1);

        assertNotNull(response);
        assertEquals(2, response.details().size());

        // Stock acumulado tras dos detalles: 100 + 50 + 30 = 180
        ArgumentCaptor<Supply> captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyRepository, times(2)).save(captor.capture());
        assertEquals(BigDecimal.valueOf(180), captor.getValue().getStockCurrent());
    }

    @Test
    @DisplayName("CH-M02-08: Crear factura - proveedor no encontrado")
    void testCreatePurchaseInvoice_proveedorNoEncontrado() {
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(supplierRepository.findById(1)).thenReturn(Optional.empty());

        assertThrows(ApiException.class,
                () -> purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1));

        verify(purchaseInvoiceRepository, never()).saveAndFlush(any(PurchaseInvoice.class));
    }

    @Test
    @DisplayName("CH-M02-08: Crear factura - insumo no encontrado")
    void testCreatePurchaseInvoice_insumoNoEncontrado() {
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(supplierRepository.findById(1)).thenReturn(Optional.of(supplier));
        when(purchaseInvoiceRepository.saveAndFlush(any(PurchaseInvoice.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(supplyRepository.findById(1)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1));

        assertTrue(ex.getMessage().contains("Insumo no encontrado"));
        verify(supplyRepository, never()).save(any(Supply.class));
    }

    @Test
    @DisplayName("CH-M02-08: Crear factura - usuario no encontrado")
    void testCreatePurchaseInvoice_usuarioNoEncontrado() {
        when(userRepository.findById(1)).thenReturn(Optional.empty());

        assertThrows(ApiException.class,
                () -> purchaseInvoiceService.createPurchaseInvoice(invoiceRequest, 1));

        verify(purchaseInvoiceRepository, never()).saveAndFlush(any(PurchaseInvoice.class));
    }
}
