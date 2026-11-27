package com.simesa.backend.dto;

import com.simesa.backend.model.Terminal;

import java.time.OffsetDateTime;

/**
 * Terminal según el contrato congelado:
 * {@code {id, code, name, areaType, authorized, createdAt}}.
 */
public record TerminalResponse(
        Integer id,
        String code,
        String name,
        String areaType,
        Boolean authorized,
        OffsetDateTime createdAt) {

    public static TerminalResponse from(Terminal terminal) {
        return new TerminalResponse(
                terminal.getId(),
                terminal.getCode(),
                terminal.getName(),
                terminal.getAreaType(),
                terminal.getIsAuthorized(),
                terminal.getCreatedAt());
    }
}
