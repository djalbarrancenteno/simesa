package com.simesa.backend.repository;

import com.simesa.backend.model.Reservation;
import com.simesa.backend.model.enums.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio JPA para la entidad {@link Reservation} (tabla {@code reservations}).
 * Consultas del Módulo 7 (Fase 7.1, {@code MODULO7_BACKEND_SPEC.md §§2.1, 3, 4}).
 * <p>
 * El listado con filtros (status/tableId/rango de fechas) resuelve en memoria sobre
 * {@code findAll()} con el patrón del salón (M3 {@code TableService.listTables}).
 */
@Repository
public interface ReservationRepository extends JpaRepository<Reservation, Integer> {

    /** Lista las reservas por estado (auto-liberación perezosa RN-R4 y filtro de listado). */
    List<Reservation> findByStatus(ReservationStatus status);

    /** ¿Tiene una mesa reservas en el estado indicado? (RN-R3/RN-R4: liberación de mesa). */
    boolean existsByTableIdAndStatus(Integer tableId, ReservationStatus status);
}
