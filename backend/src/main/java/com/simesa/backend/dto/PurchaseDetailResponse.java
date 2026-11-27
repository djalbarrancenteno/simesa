package com.simesa.backend.dto;

import com.simesa.backend.model.PurchaseDetail;

import java.math.BigDecimal;

/**
 * Respuesta de línea de detalle de factura de compra (CH-M02-08, RF-27).
 */
public record PurchaseDetailResponse(
        Integer id,
        Integer supplyId,
        String supplyName,
        BigDecimal quantityPurchased,
        BigDecimal unitCost) {

    public static PurchaseDetailResponse from(PurchaseDetail detail) {
        return new PurchaseDetailResponse(
                detail.getId(),
                detail.getSupply().getId(),
                detail.getSupply().getName(),
                detail.getQuantityPurchased(),
                detail.getUnitCost());
    }
}
