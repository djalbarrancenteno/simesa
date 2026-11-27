package com.simesa.backend.dto;

import com.simesa.backend.model.ItemModifier;

import java.math.BigDecimal;

/**
 * Respuesta de modificador sobre un ítem (RF-16, CH-M03-06).
 */
public record ModifierResponse(
        Integer id,
        String modifierName,
        BigDecimal additionalCost) {

    public static ModifierResponse from(ItemModifier modifier) {
        return new ModifierResponse(
                modifier.getId(),
                modifier.getModifierName(),
                modifier.getAdditionalCost());
    }
}
