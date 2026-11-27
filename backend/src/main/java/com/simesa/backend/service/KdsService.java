package com.simesa.backend.service;

import com.simesa.backend.dto.KdsNotificationResponse;
import com.simesa.backend.dto.KdsQueueItemResponse;
import com.simesa.backend.dto.KdsQueueOrderResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.ItemModifierRepository;
import com.simesa.backend.repository.OrderItemRepository;
import com.simesa.backend.repository.PreparationAreaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Fuente de consulta del KDS (RF-19, RF-20, RN-01, CH-M04-03): cola cronológica por área y
 * notificación visual en sala. Solo lectura: las transiciones de cocina pasan por
 * {@code OrderService.updateItem} (§4.3 / §7.5), nunca por aquí.
 * <p>
 * Trazabilidad: {@code MODULO4_BACKEND_SPEC.md §4.3}. El instante de la respuesta se obtiene
 * vía {@link Clock} inyectable para que {@code elapsedMinutes} sea determinista en pruebas
 * (§3.3 regla 4, §9.1 KDS-09); sin dependencia nueva: {@code java.time.Clock} es del JDK.
 */
@Service
public class KdsService {

    private final CustomerOrderRepository customerOrderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ItemModifierRepository itemModifierRepository;
    private final PreparationAreaRepository preparationAreaRepository;
    private final Clock clock;

    /** Constructor de producción: reloj del sistema en UTC. */
    @Autowired
    public KdsService(CustomerOrderRepository customerOrderRepository,
                      OrderItemRepository orderItemRepository,
                      ItemModifierRepository itemModifierRepository,
                      PreparationAreaRepository preparationAreaRepository) {
        this(customerOrderRepository, orderItemRepository, itemModifierRepository,
                preparationAreaRepository, Clock.systemUTC());
    }

    /** Constructor de pruebas: reloj fijo/inyectable para {@code elapsedMinutes} determinista. */
    public KdsService(CustomerOrderRepository customerOrderRepository,
                      OrderItemRepository orderItemRepository,
                      ItemModifierRepository itemModifierRepository,
                      PreparationAreaRepository preparationAreaRepository,
                      Clock clock) {
        this.customerOrderRepository = customerOrderRepository;
        this.orderItemRepository = orderItemRepository;
        this.itemModifierRepository = itemModifierRepository;
        this.preparationAreaRepository = preparationAreaRepository;
        this.clock = clock;
    }

    /**
     * Cola KDS (GET /api/kds/queue?area=, §4.3.1): comandas {@code SENT} con al menos un ítem
     * {@code PENDING/PREPARING/READY} (y del área, si se filtró), ordenadas por {@code sentAt}
     * ASC con desempate {@code orderId} ASC (FIFO de transmisión). El filtro exige el nombre
     * exacto de un área existente (404 en caso contrario, sin considerar {@code isActive}, §11.3).
     */
    @Transactional(readOnly = true)
    public List<KdsQueueOrderResponse> getQueue(String area) {
        if (area != null && preparationAreaRepository.findByName(area).isEmpty()) {
            throw ApiException.notFound("Área de preparación no encontrada");
        }
        List<CustomerOrder> sentOrders = customerOrderRepository.findByStatus(OrderStatus.SENT);
        sentOrders.sort(bySentAtThenOrderId());
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<KdsQueueOrderResponse> queue = new ArrayList<>();
        for (CustomerOrder order : sentOrders) {
            List<KdsQueueItemResponse> items = queueItemsOf(order, area, now);
            if (!items.isEmpty()) {
                queue.add(KdsQueueOrderResponse.from(order, items));
            }
        }
        return queue;
    }

    /**
     * Notificación visual en sala (GET /api/kds/notifications, §4.3.2): comandas
     * {@code OPEN|SENT} con al menos un ítem en {@code READY} (un ítem {@code DELIVERED} ya no
     * notifica), ordenadas por {@code sentAt} ASC con desempate {@code orderId} ASC.
     * Fuente de polling para la PWA de la Fase 4.2 (§11.17).
     */
    @Transactional(readOnly = true)
    public List<KdsNotificationResponse> getNotifications() {
        List<CustomerOrder> orders = customerOrderRepository
                .findByStatusIn(List.of(OrderStatus.OPEN, OrderStatus.SENT));
        orders.sort(bySentAtThenOrderId());
        List<KdsNotificationResponse> notifications = new ArrayList<>();
        for (CustomerOrder order : orders) {
            List<OrderItem> readyItems = orderItemRepository.findByOrderId(order.getId()).stream()
                    .filter(item -> item.getStatus() == ItemStatus.READY)
                    .toList();
            if (!readyItems.isEmpty()) {
                notifications.add(KdsNotificationResponse.from(order, readyItems));
            }
        }
        return notifications;
    }

    /**
     * Ítems de la comanda visibles en la cola: solo {@code PENDING/PREPARING/READY} (y del área
     * filtrada por coincidencia exacta), ordenados por {@code itemCreatedAt} ASC con desempate
     * {@code itemId} ASC (§4.3.1 reglas 2 y 3). Una comanda sin ítems visibles sale de la cola.
     */
    private List<KdsQueueItemResponse> queueItemsOf(CustomerOrder order, String area, OffsetDateTime now) {
        List<KdsQueueItemResponse> items = new ArrayList<>();
        for (OrderItem item : orderItemRepository.findByOrderId(order.getId())) {
            if (item.getStatus() != ItemStatus.PENDING
                    && item.getStatus() != ItemStatus.PREPARING
                    && item.getStatus() != ItemStatus.READY) {
                continue;
            }
            if (area != null && !area.equals(item.getDestinationArea())) {
                continue;
            }
            items.add(KdsQueueItemResponse.from(item, itemModifierRepository.findByOrderItemId(item.getId()), now));
        }
        items.sort(Comparator
                .comparing(KdsQueueItemResponse::itemCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(KdsQueueItemResponse::itemId, Comparator.nullsLast(Comparator.naturalOrder())));
        return items;
    }

    /** Orden FIFO de la cola y de las notificaciones: {@code sentAt} ASC, desempate {@code orderId} ASC. */
    private Comparator<CustomerOrder> bySentAtThenOrderId() {
        return Comparator
                .comparing(CustomerOrder::getSentAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(CustomerOrder::getId, Comparator.nullsLast(Comparator.naturalOrder()));
    }
}
