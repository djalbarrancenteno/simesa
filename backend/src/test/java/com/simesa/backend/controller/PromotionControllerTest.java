package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.PromotionRequest;
import com.simesa.backend.dto.PromotionResponse;
import com.simesa.backend.service.PromotionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas de integración para PromotionController (CH-M02-05).
 */
@ExtendWith(MockitoExtension.class)
class PromotionControllerTest {

    @Mock
    private PromotionService promotionService;

    @InjectMocks
    private PromotionController promotionController;

    private PromotionRequest promotionRequest;
    private PromotionResponse promotionResponse;

    @BeforeEach
    void setUp() {
        // PromotionRequest record requiere: name, targetType, targetId, discountType,
        // discountValue, startDate, endDate, daysOfWeek, timeStart, timeEnd, isActive
        promotionRequest = new PromotionRequest("Descuento 10%", "product", 1, "percentage",
                BigDecimal.valueOf(10.00),
                LocalDate.now().minusDays(5), LocalDate.now().plusDays(5), "1,2,3,4,5",
                LocalTime.of(8, 0), LocalTime.of(22, 0), true);

        promotionResponse = new PromotionResponse(1, "Descuento 10%", "product", 1, "percentage",
                BigDecimal.valueOf(10.00),
                LocalDate.now().minusDays(5), LocalDate.now().plusDays(5), "1,2,3,4,5",
                LocalTime.of(8, 0), LocalTime.of(22, 0), true);
    }

    @Test
    @DisplayName("CH-M02-05: Listar promociones")
    void testListPromotions() {
        when(promotionService.listPromotions(Boolean.TRUE, null, null))
                .thenReturn(java.util.Collections.singletonList(promotionResponse));

        List<PromotionResponse> result = promotionController.listPromotions(Boolean.TRUE, null, null);

        assertFalse(result.isEmpty());
        assertEquals("Descuento 10%", result.get(0).name());
        verify(promotionService).listPromotions(Boolean.TRUE, null, null);
    }

    @Test
    @DisplayName("CH-M02-05: Crear promoción")
    void testCreatePromotion() {
        when(promotionService.createPromotion(promotionRequest)).thenReturn(promotionResponse);

        PromotionResponse result = promotionController.createPromotion(promotionRequest);

        assertNotNull(result);
        assertEquals("Descuento 10%", result.name());
        verify(promotionService).createPromotion(promotionRequest);
    }

    @Test
    @DisplayName("CH-M02-05: Actualizar promoción")
    void testUpdatePromotion() {
        when(promotionService.updatePromotion(1, promotionRequest)).thenReturn(promotionResponse);

        PromotionResponse result = promotionController.updatePromotion(1, promotionRequest);

        assertNotNull(result);
        assertEquals("Descuento 10%", result.name());
        verify(promotionService).updatePromotion(1, promotionRequest);
    }

    @Test
    @DisplayName("CH-M02-05: Desactivar promoción")
    void testDeactivatePromotion() {
        when(promotionService.deactivatePromotion(1))
                .thenReturn(new MessageResponse("Promocion desactivada correctamente"));

        MessageResponse result = promotionController.deactivatePromotion(1);

        assertNotNull(result);
        assertTrue(result.message().contains("desactivada"));
        verify(promotionService).deactivatePromotion(1);
    }

    @Test
    @DisplayName("CH-M02-05: Listar promociones por tipo objetivo")
    void testListPromotionsByTargetType() {
        when(promotionService.listPromotions(null, "product", 1))
                .thenReturn(java.util.Collections.singletonList(promotionResponse));

        List<PromotionResponse> result = promotionController.listPromotions(null, "product", 1);

        assertFalse(result.isEmpty());
        assertEquals("product", result.get(0).targetType());
        verify(promotionService).listPromotions(null, "product", 1);
    }
}
