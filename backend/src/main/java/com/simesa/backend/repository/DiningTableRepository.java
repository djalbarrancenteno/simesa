package com.simesa.backend.repository;

import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.enums.TableStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio JPA para la entidad {@link DiningTable} (tabla {@code `tables`}).
 * Consultas mínimas de la Fase 3.1 (CH-M03-01/02, {@code MODULO3_BACKEND_SPEC.md §2.9}).
 */
@Repository
public interface DiningTableRepository extends JpaRepository<DiningTable, Integer> {

    /** Lista las mesas de un sector. */
    List<DiningTable> findBySectorId(Integer sectorId);

    /** Lista las mesas por estado operativo. */
    List<DiningTable> findByStatus(TableStatus status);

    /** Lista las mesas por estado de habilitación. */
    List<DiningTable> findByIsActive(Boolean isActive);

    /** Busca una mesa por su identificador único (UK {@code uk_tables_number_identifier}). */
    Optional<DiningTable> findByNumberIdentifier(String numberIdentifier);

    /** Verifica la existencia de una mesa por identificador (UK {@code uk_tables_number_identifier}). */
    boolean existsByNumberIdentifier(String numberIdentifier);

    /** Lista las mesas activas de un sector. */
    List<DiningTable> findBySectorIdAndIsActiveTrue(Integer sectorId);

    /**
     * Obtiene la mesa con bloqueo pesimista (RN-06 / RF-12: una sola comanda activa por mesa).
     * Utiliza el lock de escritura para serializar aperturas de comandas sobre la misma mesa.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from DiningTable t where t.id = :id")
    Optional<DiningTable> findByIdForUpdate(@Param("id") Integer id);
}
