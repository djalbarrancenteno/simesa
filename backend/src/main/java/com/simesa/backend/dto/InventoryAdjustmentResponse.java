package com.simesa.backend.dto;

import com.simesa.backend.model.InventoryAdjustment;

import java.math.BigDecimal;

/**
 * Respuesta de ajuste de inventario / merma (CH-M02-10, RF-29).
 */
public record InventoryAdjustmentResponse(
        Integer id,
        Integer supplyId,
        String supplyName,
        Integer userId,
        String userName,
        String adjustmentType,
        BigDecimal quantity,
        String reason) {

    public static InventoryAdjustmentResponse from(InventoryAdjustment adjustment,
                                                   String supplyName,
                                                   String userName) {
        return new InventoryAdjustmentResponse(
                adjustment.getId(),
                adjustment.getSupply().getId(),
                supplyName,
                adjustment.getUser().getId(),
                userName,
                adjustment.getAdjustmentType(),
                adjustment.getQuantity(),
                adjustment.getReason());
    }
}
