package com.simesa.backend.repository;

import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.enums.CashShiftStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio JPA de la entidad {@link CashShift} (tabla {@code cash_shifts}).
 * <p>
 * Consultas m�nimas del M�dulo 5 ({@code MODULO5_BACKEND_SPEC.md �2.9}).
 * RN-08 (un solo turno OPEN por cajero) se garantiza en la capa de servicio con
 * {@code existsByUserIdAndStatus} + bloqueo pesimista sobre la fila de {@code users}
 * en la misma transacci�n (patr�n RN-06 de M3); {@code findByIdForUpdate} serializa
 * el cierre/arqueo del mismo turno.
 */
@Repository
public interface CashShiftRepository extends JpaRepository<CashShift, Integer> {

    /** Verifica si el cajero ya tiene un turno en el estado indicado (RN-08). */
    boolean existsByUserIdAndStatus(Integer userId, CashShiftStatus status);

    /** Lista los turnos de un cajero en un estado (filtro combinado del listado). */
    List<CashShift> findByUserIdAndStatus(Integer userId, CashShiftStatus status);

    /** Lista los turnos por estado (filtro del listado). */
    List<CashShift> findByStatus(CashShiftStatus status);

    /** Lista los turnos de un cajero (filtro del listado). */
    List<CashShift> findByUserId(Integer userId);

    /** Lista todos los turnos por apertura descendente (orden base del listado). */
    List<CashShift> findAllByOrderByOpenedAtDesc();

    /** Turno activo (OPEN) m�s reciente del cajero: base de {@code GET /api/cash-shifts/active}. */
    List<CashShift> findTopByUserIdAndStatusOrderByOpenedAtDesc(Integer userId, CashShiftStatus status);

    /**
     * Obtiene el turno con bloqueo pesimista de escritura: serializa el cierre/arqueo
     * (un solo acta por turno) y, junto con el bloqueo de la fila de {@code users},
     * garantiza un-turno-por-cajero bajo concurrencia (�2.2 / �4.2.5).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CashShift c where c.id = :id")
    Optional<CashShift> findByIdForUpdate(@Param("id") Integer id);
}
