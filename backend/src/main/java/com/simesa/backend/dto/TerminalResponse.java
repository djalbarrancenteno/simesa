package com.simesa.backend.dto;

import com.simesa.backend.model.Terminal;

import java.time.OffsetDateTime;

/**
 * Terminal según el contrato congelado:
 * {@code {id, code, name, areaType, authorized, createdAt}}, ampliado (RF-04,
 * 27-11-2026) con {@code connectionStatus} ({@code DISCONNECTED} | {@code CONNECTED},
 * código en inglés) y {@code connectionStatusLabel} (solo presentación).
 */
public record TerminalResponse(
        Integer id,
        String code,
        String name,
        String areaType,
        Boolean authorized,
        String connectionStatus,
        String connectionStatusLabel,
        OffsetDateTime createdAt) {

    public static TerminalResponse from(Terminal terminal) {
        return new TerminalResponse(
                terminal.getId(),
                terminal.getCode(),
                terminal.getName(),
                terminal.getAreaType(),
                terminal.getIsAuthorized(),
                terminal.getConnectionStatus().name(),
                terminal.getConnectionStatus().getLabel(),
                terminal.getCreatedAt());
    }
}
