package com.simesa.backend.dto;

import com.simesa.backend.model.Promotion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Respuesta de promoción (CH-M02-05, Could Have).
 */
public record PromotionResponse(
        Integer id,
        String name,
        String targetType,
        Integer targetId,
        String discountType,
        BigDecimal discountValue,
        LocalDate startDate,
        LocalDate endDate,
        String daysOfWeek,
        LocalTime timeStart,
        LocalTime timeEnd,
        Boolean isActive) {

    public static PromotionResponse from(Promotion promotion) {
        return new PromotionResponse(
                promotion.getId(),
                promotion.getName(),
                promotion.getTargetType(),
                promotion.getTargetId(),
                promotion.getDiscountType(),
                promotion.getDiscountValue(),
                promotion.getStartDate(),
                promotion.getEndDate(),
                promotion.getDaysOfWeek(),
                promotion.getTimeStart(),
                promotion.getTimeEnd(),
                promotion.getIsActive());
    }
}
