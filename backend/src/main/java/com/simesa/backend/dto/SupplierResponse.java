package com.simesa.backend.dto;

import com.simesa.backend.model.Supplier;

/**
 * Respuesta de proveedor (CH-M02-07).
 */
public record SupplierResponse(
        Integer id,
        String taxId,
        String name,
        String phone,
        String email,
        String address,
        Boolean isActive) {

    public static SupplierResponse from(Supplier supplier) {
        return new SupplierResponse(
                supplier.getId(),
                supplier.getTaxId(),
                supplier.getName(),
                supplier.getPhone(),
                supplier.getEmail(),
                supplier.getAddress(),
                supplier.getIsActive());
    }
}
