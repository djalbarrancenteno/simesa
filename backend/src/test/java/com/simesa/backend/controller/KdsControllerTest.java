package com.simesa.backend.controller;

import com.simesa.backend.dto.KdsNotificationResponse;
import com.simesa.backend.dto.KdsQueueOrderResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.KdsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para KdsController (RF-20, CH-M04-03,
 * MODULO4_BACKEND_SPEC.md §9.2): Mockito puro, sin MockMvc. La verificación de
 * los @PreAuthorize es responsabilidad de @security (doctrina M3 §9.2).
 */
@ExtendWith(MockitoExtension.class)
class KdsControllerTest {

    @Mock
    private KdsService kdsService;

    @InjectMocks
    private KdsController kdsController;

    private KdsQueueOrderResponse queueEntry;

    @BeforeEach
    void setUp() {
        queueEntry = new KdsQueueOrderResponse(12, "M-03", "Salón Principal", 2, "María González",
                OffsetDateTime.parse("2026-11-27T14:03:00Z"), List.of());
    }

    @Test
    @DisplayName("M4 §4.3.1: cola sin parametro area delega null (todas las areas)")
    void testGetQueueWithoutAreaDelegatesNull() {
        when(kdsService.getQueue(null)).thenReturn(List.of(queueEntry));

        List<KdsQueueOrderResponse> result = kdsController.getQueue(null);

        assertEquals(1, result.size());
        assertEquals(12, result.get(0).orderId());
        verify(kdsService).getQueue(null);
    }

    @Test
    @DisplayName("M4 §4.3.1: cola con area delega el filtro exacto por nombre")
    void testGetQueueWithAreaDelegates() {
        when(kdsService.getQueue("Cocina")).thenReturn(List.of(queueEntry));

        List<KdsQueueOrderResponse> result = kdsController.getQueue("Cocina");

        assertEquals(1, result.size());
        assertEquals("M-03", result.get(0).tableNumber());
        verify(kdsService).getQueue("Cocina");
    }

    @Test
    @DisplayName("M4 §9.2: el 404 del área inexistente se propaga con su estado")
    void testGetQueuePropagatesAreaNotFound() {
        when(kdsService.getQueue("Parrilla"))
                .thenThrow(ApiException.notFound("Área de preparación no encontrada"));

        ApiException ex = assertThrows(ApiException.class, () -> kdsController.getQueue("Parrilla"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Área de preparación no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("M4 §4.3.2: notificaciones delegan en el servicio y devuelven la lista")
    void testGetNotificationsDelegates() {
        KdsNotificationResponse notification = new KdsNotificationResponse(12, "M-03", "Salón Principal",
                2, List.of("Pasta Carbonara", "Tequeños"));
        when(kdsService.getNotifications()).thenReturn(List.of(notification));

        List<KdsNotificationResponse> result = kdsController.getNotifications();

        assertEquals(1, result.size());
        assertEquals(2, result.get(0).readyItemsCount());
        verify(kdsService).getNotifications();
    }
}
