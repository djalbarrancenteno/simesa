package com.simesa.backend.repository;

import com.simesa.backend.model.SupplyReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/**
 * Repositorio JPA para la entidad {@link SupplyReservation} (tabla {@code supply_reservations}).
 * Consultas y liberaciones mínimas de la Fase 4.1 (CH-M04-02, {@code MODULO4_BACKEND_SPEC.md §2.8 / §6}).
 * Liberar una reserva es borrar físicamente la fila (§2.5 / §11.7): al no existir filas
 * liberadas, la suma de cantidades por insumo es directa.
 */
@Repository
public interface SupplyReservationRepository extends JpaRepository<SupplyReservation, Integer> {

    /** Lista las reservas de un ítem de comanda (exclusión de filas propias al re-validar, §6.3). */
    List<SupplyReservation> findByOrderItemId(Integer orderItemId);

    /** Lista las reservas de un insumo (todas las filas existentes están activas, §2.5). */
    List<SupplyReservation> findBySupplyId(Integer supplyId);

    /** Libera (borra físicamente) las reservas de un ítem (anulación o paso a PREPARING, §6.2). */
    void deleteByOrderItemId(Integer orderItemId);

    /** Libera (borra físicamente) las reservas de varios ítems en una sola operación. */
    void deleteByOrderItemIdIn(List<Integer> orderItemIds);

    /** Libera (borra físicamente) todas las reservas de una comanda (anulación total, §6.2 / §7.2). */
    @Modifying
    @Query("delete from SupplyReservation r where r.orderItem.order.id = :orderId")
    void deleteByOrderId(@Param("orderId") Integer orderId);

    /** Suma las cantidades reservadas activas de un insumo (RF-09 / RN-05: disponibilidad
     * descontando el stock reservado por órdenes en curso; {@code 0} si no hay filas). */
    @Query("select coalesce(sum(r.quantity), 0) from SupplyReservation r where r.supply.id = :supplyId")
    BigDecimal reservedActive(@Param("supplyId") Integer supplyId);
}
