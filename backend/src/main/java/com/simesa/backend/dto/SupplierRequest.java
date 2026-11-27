package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Solicitud de creación o actualización de un proveedor (CH-M02-07, Should Have, RF-26).
 */
public record SupplierRequest(
        @NotBlank(message = "El RIF/fiscal es obligatorio") String taxId,
        @NotBlank(message = "El nombre del proveedor es obligatorio") String name,
        String phone,
        String email,
        String address,
        Boolean isActive) {
}
