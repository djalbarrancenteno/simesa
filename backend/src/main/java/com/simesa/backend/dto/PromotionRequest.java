package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Solicitud de creación o actualización de una promoción (CH-M02-05, Could Have, RF-10).
 */
public record PromotionRequest(
        @NotBlank String name,
        @NotBlank String targetType,
        @NotNull Integer targetId,
        @NotBlank String discountType,
        @NotNull @Positive BigDecimal discountValue,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @NotBlank String daysOfWeek,
        @NotNull LocalTime timeStart,
        @NotNull LocalTime timeEnd,
        Boolean isActive) {
}
