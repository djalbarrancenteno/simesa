package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Entidad base que proporciona campos de fecha y sincronización comunes.
 * Todas las entidades de dominio (User, Terminal, Role) deben extender esta clase.
 * <p>
 * RNF-01, RNF-09: soportes de sincronización offline.
 * CH-M01-02: campos UTC consistentes en todas las entidades JPA.
 */
@MappedSuperclass
public class Auditable {

    /** Marca de tiempo UTC de creación (NO actualizable). */
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /** Marca de tiempo UTC de la última modificación (NO actualizable). */
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Estado de sincronización para resolución de conflictos offline.
     * Valores: PENDING, SYNCED, CONFLICT.
     */
    @Column(name = "sync_status", length = 20, nullable = false)
    private String syncStatus = "PENDING";

    /** Marca de tiempo UTC de creación (ejecutado antes del persist). */
    @PrePersist
    public void onCreate() {
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        updatedAt = createdAt;
        syncStatus = "PENDING";
    }

    /** Marca de tiempo UTC de la última actualización (ejecutado antes del update). */
    @PreUpdate
    public void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getSyncStatus() {
        return syncStatus;
    }

    public void setSyncStatus(String syncStatus) {
        this.syncStatus = syncStatus;
    }
}