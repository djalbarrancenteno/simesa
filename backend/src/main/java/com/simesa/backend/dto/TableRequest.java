package com.simesa.backend.dto;

import com.simesa.backend.model.enums.TableStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Solicitud de creación o actualización de una mesa (CH-M03-01, CH-M03-02, RF-11, RF-12).
 * <p>
 * Los defaults operativos se aplican en el servicio: capacity=4, status=AVAILABLE, isActive=true.
 */
public record TableRequest(
        @NotNull(message = "El sector es obligatorio") Integer sectorId,
        @NotBlank(message = "El identificador de la mesa es obligatorio")
        @Size(max = 30, message = "El identificador de la mesa no puede exceder 30 caracteres")
        String numberIdentifier,
        @Min(value = 1, message = "La capacidad debe ser mayor o igual a 1") Integer capacity,
        TableStatus status,
        Boolean isActive) {
}
