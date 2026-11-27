package com.simesa.backend.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Conflicto detectado durante la sincronización offline (CH-M03-08, §6.4).
 * <p>
 * Tipos: {@code SERVER_NEWER}, {@code STALE}, {@code INVALID_TRANSITION}, {@code VALIDATION_ERROR},
 * {@code NOT_FOUND}, {@code TABLE_OCCUPIED}, {@code TABLE_NOT_AVAILABLE}, {@code CUSTODY_DENIED}.
 */
public record OrderSyncConflict(
        UUID clientUuid,
        UUID itemClientUuid,
        String type,
        String message,
        OffsetDateTime serverUpdatedAt) {
}
