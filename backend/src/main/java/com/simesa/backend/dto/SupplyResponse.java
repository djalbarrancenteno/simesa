package com.simesa.backend.dto;

import com.simesa.backend.model.Supply;

import java.math.BigDecimal;

/**
 * Respuesta de insumo / suministro (CH-M02-06).
 */
public record SupplyResponse(
        Integer id,
        String code,
        String name,
        String unitBase,
        String unitPurchase,
        BigDecimal conversionFactor,
        BigDecimal unitCost,
        BigDecimal stockCurrent,
        BigDecimal minStock,
        Boolean isActive) {

    public static SupplyResponse from(Supply supply) {
        return new SupplyResponse(
                supply.getId(),
                supply.getCode(),
                supply.getName(),
                supply.getUnitBase(),
                supply.getUnitPurchase(),
                supply.getConversionFactor(),
                supply.getUnitCost(),
                supply.getStockCurrent(),
                supply.getMinStock(),
                supply.getIsActive());
    }
}
