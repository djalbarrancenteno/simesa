package com.simesa.backend.repository;

import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.enums.ItemStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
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

    /** Lista los ítems de una comanda por estado (KDS). */
    List<OrderItem> findByOrderIdAndStatus(Integer orderId, ItemStatus status);

    /** Verifica la existencia de un ítem en una comanda (idempotencia de ítems offline). */
    boolean existsByOrderIdAndClientUuid(Integer orderId, UUID clientUuid);
}
