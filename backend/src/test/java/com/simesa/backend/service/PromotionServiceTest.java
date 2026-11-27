package com.simesa.backend.service;

import com.simesa.backend.dto.PromotionRequest;
import com.simesa.backend.dto.PromotionResponse;
import com.simesa.backend.model.Promotion;
import com.simesa.backend.repository.PromotionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para PromotionService (CH-M02-05).
 */
@ExtendWith(MockitoExtension.class)
class PromotionServiceTest {

    @Mock
    private PromotionRepository promotionRepository;

    @InjectMocks
    private PromotionService promotionService;

    private Promotion promotion;
    private PromotionRequest promotionRequest;

    @BeforeEach
    void setUp() {
        promotion = buildPromotion("Descuento 10%",
                LocalDate.now().minusDays(5), LocalDate.now().plusDays(5),
                "percentage", BigDecimal.valueOf(10.00));

        // PromotionRequest record requiere: name, targetType, targetId, discountType,
        // discountValue, startDate, endDate, daysOfWeek, timeStart, timeEnd, isActive
        promotionRequest = new PromotionRequest("Descuento 10%", "product", 1, "percentage",
                BigDecimal.valueOf(10.00),
                LocalDate.now().minusDays(5), LocalDate.now().plusDays(5), "1,2,3,4,5",
                LocalTime.of(8, 0), LocalTime.of(22, 0), true);
    }

    private Promotion buildPromotion(String name, LocalDate start, LocalDate end,
                                     String discountType, BigDecimal discountValue) {
        Promotion p = new Promotion();
        p.setId(1);
        p.setName(name);
        p.setTargetType("product");
        p.setTargetId(1);
        p.setDiscountType(discountType);
        p.setDiscountValue(discountValue);
        p.setStartDate(start);
        p.setEndDate(end);
        p.setDaysOfWeek("1,2,3,4,5");
        p.setTimeStart(LocalTime.of(8, 0));
        p.setTimeEnd(LocalTime.of(22, 0));
        p.setIsActive(true);
        return p;
    }

    @Test
    @DisplayName("CH-M02-05: Crear promocion")
    void testCreatePromotion() {
        when(promotionRepository.saveAndFlush(any(Promotion.class))).thenReturn(promotion);

        PromotionResponse response = promotionService.createPromotion(promotionRequest);

        assertNotNull(response);
        assertEquals("Descuento 10%", response.name());
        verify(promotionRepository).saveAndFlush(any(Promotion.class));
    }

    @Test
    @DisplayName("CH-M02-05: Actualizar promocion")
    void testUpdatePromotion() {
        when(promotionRepository.findById(1)).thenReturn(Optional.of(promotion));
        when(promotionRepository.save(any(Promotion.class))).thenReturn(promotion);

        PromotionResponse response = promotionService.updatePromotion(1, promotionRequest);

        assertNotNull(response);
        assertEquals("Descuento 10%", response.name());
        verify(promotionRepository).save(any(Promotion.class));
    }

    @Test
    @DisplayName("CH-M02-05: Desactivar promocion")
    void testDeactivatePromotion() {
        when(promotionRepository.findById(1)).thenReturn(Optional.of(promotion));

        promotionService.deactivatePromotion(1);

        ArgumentCaptor<Promotion> captor = ArgumentCaptor.forClass(Promotion.class);
        verify(promotionRepository).save(captor.capture());
        assertEquals(Boolean.FALSE, captor.getValue().getIsActive());
    }

    @Test
    @DisplayName("CH-M02-05: Listar promociones activas y vigentes")
    void testListPromotionsVigentes() {
        when(promotionRepository.findAll()).thenReturn(Collections.singletonList(promotion));

        List<PromotionResponse> responses = promotionService.listPromotions(Boolean.TRUE, null, null);

        assertFalse(responses.isEmpty());
        assertEquals(1, responses.size());
    }

    @Test
    @DisplayName("CH-M02-05: Listar promociones que aun no comienzan")
    void testListPromotionsExpiradas() {
        Promotion futura = buildPromotion("Promocion Futura",
                LocalDate.now().plusDays(10), LocalDate.now().plusDays(20),
                "percentage", BigDecimal.valueOf(10.00));
        when(promotionRepository.findAll()).thenReturn(Collections.singletonList(futura));

        List<PromotionResponse> responses = promotionService.listPromotions(Boolean.TRUE, null, null);

        assertTrue(responses.isEmpty(),
                "Las promociones no deberian estar vigentes si aun no comienzan");
    }

    @Test
    @DisplayName("CH-M02-05: Listar promociones por tipo objetivo")
    void testListPromotionsByTargetType() {
        when(promotionRepository.findAll()).thenReturn(Collections.singletonList(promotion));

        List<PromotionResponse> responses = promotionService.listPromotions(null, "product", 1);

        assertFalse(responses.isEmpty());
        assertEquals(1, responses.size());
        assertEquals("product", responses.get(0).targetType());
    }

    @Test
    @DisplayName("CH-M02-05: Promocion con tipo monto fijo")
    void testPromotionFixedAmount() {
        Promotion fija = buildPromotion("Descuento Fijo",
                LocalDate.now().minusDays(5), LocalDate.now().plusDays(5),
                "fixed_amount", BigDecimal.valueOf(50.00));
        when(promotionRepository.findAll()).thenReturn(Collections.singletonList(fija));

        List<PromotionResponse> responses = promotionService.listPromotions(Boolean.TRUE, null, null);

        assertFalse(responses.isEmpty());
        assertEquals(BigDecimal.valueOf(50.00), responses.get(0).discountValue());
    }
}
