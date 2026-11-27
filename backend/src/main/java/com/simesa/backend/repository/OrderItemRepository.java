package com.simesa.backend.repository;

import com.simesa.backend.model.OrderItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repositorio JPA para la entidad {@link OrderItem} (tabla {@code order_items}).
 * Consultas mínimas de la Fase 3.1 (CH-M03-06/07, {@code MODULO3_BACKEND_SPEC.md §2.9}).
 */
@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Integer> {

    /** Lista los ítems de una comanda. */
    List<OrderItem> findByOrderId(Integer orderId);

    /** Busca un ítem por comanda y {@code client_uuid} (idempotencia de ítems offline). */
    List<OrderItem> findByOrderIdAndClientUuid(Integer orderId, UUID clientUuid);

    /** Verifica la existencia de un ítem en una comanda (idempotencia de ítems offline). */
    boolean existsByOrderIdAndClientUuid(Integer orderId, UUID clientUuid);

    /**
     * Obtiene el ítem con bloqueo pesimista para las transiciones de despacho
     * {@code PENDING→PREPARING} (hallazgo seguridad H1, revisión de seguridad de la Fase 4.1;
     * {@code MODULO4_BACKEND_SPEC.md §6.3 / §7.5}): cierra la carrera TOCTOU en la que dos
     * pantallas KDS concurrentes leen ambas {@code PENDING} y deducen stock por duplicado.
     * Patrón idéntico al {@code findByIdForUpdate} de {@code CustomerOrderRepository}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from OrderItem i where i.id = :id")
    Optional<OrderItem> findByIdForUpdate(@Param("id") Integer id);
}
