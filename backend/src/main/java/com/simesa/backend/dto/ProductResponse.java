package com.simesa.backend.dto;

import com.simesa.backend.model.Product;

import java.math.BigDecimal;

/**
 * Respuesta de producto (CH-M02-02, CH-M02-04). Incluye disponibilidad dinámica (RF-09).
 */
public record ProductResponse(
        Integer id,
        Integer categoryId,
        String categoryName,
        String name,
        String description,
        BigDecimal basePrice,
        Boolean isComposite,
        BigDecimal stockCurrent,
        String destinationArea,
        Boolean isActive,
        Boolean available) {

    public static ProductResponse from(Product product, Boolean available) {
        return new ProductResponse(
                product.getId(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getName(),
                product.getDescription(),
                product.getBasePrice(),
                product.getIsComposite(),
                product.getStockCurrent(),
                product.getDestinationArea(),
                product.getIsActive(),
                available);
    }
}
