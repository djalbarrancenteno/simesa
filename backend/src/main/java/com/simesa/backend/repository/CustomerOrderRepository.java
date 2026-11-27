package com.simesa.backend.repository;

import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.enums.OrderStatus;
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
 * Repositorio JPA para la entidad {@link CustomerOrder} (tabla {@code orders}).
 * Consultas mínimas de la Fase 3.1 (CH-M03-03/07/08, {@code MODULO3_BACKEND_SPEC.md §2.9}).
 */
@Repository
public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Integer> {

    /** Busca la comanda activa/replay por su {@code client_uuid} (idempotencia offline). */
    Optional<CustomerOrder> findByClientUuid(UUID clientUuid);

    /** Lista las comandas de una mesa en los estados indicados (RN-06). */
    List<CustomerOrder> findByTableIdAndStatusIn(Integer tableId, List<OrderStatus> statuses);

    /** Verifica si una mesa tiene comanda activa (estados OPEN/SENT). */
    boolean existsByTableIdAndStatusIn(Integer tableId, List<OrderStatus> statuses);

    /** Cuenta las comandas abiertas/enviadas de un mesonero (RF-05, CH-M01-05). */
    long countByUserIdAndStatusIn(Integer userId, List<OrderStatus> statuses);

    /** Lista las comandas por estado. */
    List<CustomerOrder> findByStatus(OrderStatus status);

    /** Lista las comandas en varios estados (notificaciones KDS OPEN|SENT,
     * {@code MODULO4_BACKEND_SPEC.md §2.8 / §4.3.2}). */
    List<CustomerOrder> findByStatusIn(List<OrderStatus> statuses);

    /** Lista las comandas de un mesonero. */
    List<CustomerOrder> findByUserId(Integer userId);

    /** Lista las comandas ordenadas por fecha de creación descendente. */
    List<CustomerOrder> findAllByOrderByCreatedAtDesc();

    /**
     * Obtiene la comanda con bloqueo pesimista (RN-06: una sola comanda activa por mesa).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> findByIdForUpdate(@Param("id") Integer id);
}
