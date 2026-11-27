package com.simesa.backend.controller;

import com.simesa.backend.dto.CollectPaymentRequest;
import com.simesa.backend.dto.InvoiceResponse;
import com.simesa.backend.dto.PaymentRequestItem;
import com.simesa.backend.dto.VoidInvoiceRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.PaymentMethod;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para InvoiceController (§9.4), sin MockMvc: 201 en el cobro,
 * delegación de filtros GET, delegación de void y userId resuelto del SecurityContext
 * (nunca del body).
 */
@ExtendWith(MockitoExtension.class)
class InvoiceControllerTest {

    @Mock
    private InvoiceService invoiceService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private InvoiceController invoiceController;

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

    private void authenticate(String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("cajero", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        when(userRepository.findByUsername("cajero")).thenReturn(Optional.of(user));
    }

    private CollectPaymentRequest sampleRequest() {
        return new CollectPaymentRequest(List.of(
                new PaymentRequestItem(PaymentMethod.CASH_FC, null, new BigDecimal("10.00"), null),
                new PaymentRequestItem(PaymentMethod.CASH_LCU, new BigDecimal("449.20"), null, null)),
                "María Pérez", "V-12345678", "LCU");
    }

    private InvoiceResponse sampleInvoiceResponse() {
        return new InvoiceResponse(500, "FAC-000001", 47, "M-03", 1, "Carla Cajera",
                null, "María Pérez", "V-12345678", new BigDecimal("620.00"),
                new BigDecimal("99.20"), new BigDecimal("10.80"), new BigDecimal("730.00"),
                new BigDecimal("36.0000"), List.of(), List.of(), false, null, null, null, null, null,
                null, null);
    }

    @Test
    @DisplayName("Cobro responde 201 con el userId del SecurityContext")
    void testCollectPaymentCreated() {
        authenticate("cashier");
        InvoiceResponse serviceResponse = sampleInvoiceResponse();
        when(invoiceService.collectPayment(eq(47), any(CollectPaymentRequest.class), eq(5), eq("cashier")))
                .thenReturn(serviceResponse);

        ResponseEntity<InvoiceResponse> entity = invoiceController.collectPayment(47, sampleRequest());

        assertEquals(201, entity.getStatusCode().value());
        assertEquals("FAC-000001", entity.getBody().sequentialNumber());
        verify(invoiceService).collectPayment(eq(47), any(CollectPaymentRequest.class), eq(5), eq("cashier"));
    }

    @Test
    @DisplayName("RN-08: el cobro propaga 409 sin turno abierto")
    void testCollectPaymentRn08Propagated() {
        authenticate("cashier");
        when(invoiceService.collectPayment(eq(47), any(CollectPaymentRequest.class), eq(5), eq("cashier")))
                .thenThrow(ApiException.conflict("No tiene un turno de caja abierto"));

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceController.collectPayment(47, sampleRequest()));

        assertEquals("No tiene un turno de caja abierto", ex.getMessage());
    }

    @Test
    @DisplayName("GET /api/invoices delega los filtros cashShiftId/orderId con contexto autenticado")
    void testListInvoicesDelegates() {
        authenticate("cashier");
        when(invoiceService.getInvoices(1, null, 5, "cashier")).thenReturn(List.of(sampleInvoiceResponse()));

        List<InvoiceResponse> result = invoiceController.listInvoices(1, null);

        assertEquals(1, result.size());
        verify(invoiceService).getInvoices(1, null, 5, "cashier");
    }

    @Test
    @DisplayName("GET /api/invoices/{id} delega id + contexto autenticado")
    void testGetInvoiceDelegates() {
        authenticate("cashier");
        when(invoiceService.getInvoice(500, 5, "cashier")).thenReturn(sampleInvoiceResponse());

        InvoiceResponse response = invoiceController.getInvoice(500);

        assertEquals("FAC-000001", response.sequentialNumber());
        verify(invoiceService).getInvoice(500, 5, "cashier");
    }

    @Test
    @DisplayName("GET factura ajena propaga 403")
    void testGetInvoiceForbiddenPropagated() {
        authenticate("cashier");
        when(invoiceService.getInvoice(500, 5, "cashier"))
                .thenThrow(ApiException.forbidden("Solo un administrador puede consultar facturas de otros turnos"));

        ApiException ex = assertThrows(ApiException.class, () -> invoiceController.getInvoice(500));

        assertEquals("Solo un administrador puede consultar facturas de otros turnos", ex.getMessage());
    }

    @Test
    @DisplayName("void delega id/reason/inventoryAction con el admin del SecurityContext")
    void testVoidInvoiceDelegates() {
        authenticate("admin");
        VoidInvoiceRequest request = new VoidInvoiceRequest("Error de caja duplicado", com.simesa.backend.model.enums.InventoryAction.WASTE);
        when(invoiceService.voidInvoice(500, request, 5, "admin")).thenReturn(sampleInvoiceResponse());

        InvoiceResponse response = invoiceController.voidInvoice(500, request);

        assertEquals(500, response.id());
        verify(invoiceService).voidInvoice(500, request, 5, "admin");
    }

    @Test
    @DisplayName("Doble anulación propaga 409")
    void testVoidInvoiceConflictPropagated() {
        authenticate("admin");
        VoidInvoiceRequest request = new VoidInvoiceRequest("Error", com.simesa.backend.model.enums.InventoryAction.WASTE);
        when(invoiceService.voidInvoice(eq(500), any(VoidInvoiceRequest.class), eq(5), eq("admin")))
                .thenThrow(ApiException.conflict("La factura ya está anulada"));

        ApiException ex = assertThrows(ApiException.class, () -> invoiceController.voidInvoice(500, request));

        assertEquals("La factura ya está anulada", ex.getMessage());
    }

    @Test
    @DisplayName("Sin sesión el cobro responde 401 (Sesión inválida)")
    void testCollectPaymentWithoutSession() {
        ApiException ex = assertThrows(ApiException.class, () -> invoiceController.collectPayment(47, sampleRequest()));

        assertEquals(org.springframework.http.HttpStatus.UNAUTHORIZED, ex.getStatus());
    }
}