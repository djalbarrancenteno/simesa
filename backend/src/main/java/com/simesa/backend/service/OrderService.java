package com.simesa.backend.service;

import com.simesa.backend.dto.ModifierRequest;
import com.simesa.backend.dto.OrderItemRequest;
import com.simesa.backend.dto.OrderItemResponse;
import com.simesa.backend.dto.OrderItemUpdateRequest;
import com.simesa.backend.dto.OrderMergeRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.OrderStatusUpdateRequest;
import com.simesa.backend.dto.OrderTransferRequest;
import com.simesa.backend.dto.OrderRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.ItemModifierRepository;
import com.simesa.backend.repository.OrderItemRepository;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gestión de comandas: apertura, consulta, transiciones de estado, ítems,
 * traslado y fusión (RF-12, RF-13, RF-15, RF-16, RF-17, RN-01, RN-04, RN-05, RN-06).
 * <p>
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §§4.4, §4.5, §4.6, §7}.
 */
@Service
public class OrderService {

    /** Matriz de transiciones de estado de comanda por rol (RF-13, RF-21, RN-01, CH-M03-07). */
    public static final Map<OrderStatus, Map<OrderStatus, Set<String>>> ORDER_TRANSITIONS = Map.of(
            OrderStatus.OPEN, Map.of(
                    OrderStatus.SENT, Set.of("waiter", "admin"),
                    OrderStatus.PREBILL, Set.of("cashier", "admin"),
                    OrderStatus.CANCELLED, Set.of("waiter", "admin")),
            OrderStatus.SENT, Map.of(
                    OrderStatus.PREBILL, Set.of("cashier", "admin"),
                    OrderStatus.CANCELLED, Set.of("waiter", "admin")),
            OrderStatus.PREBILL, Map.of(
                    OrderStatus.OPEN, Set.of("cashier", "admin"),
                    OrderStatus.PAID, Set.of("cashier", "admin"),
                    OrderStatus.CANCELLED, Set.of("admin")));

    private final CustomerOrderRepository customerOrderRepository;
    private final DiningTableRepository diningTableRepository;
    private final OrderItemRepository orderItemRepository;
    private final ItemModifierRepository itemModifierRepository;
    private final ProductService productService;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    public OrderService(CustomerOrderRepository customerOrderRepository,
                        DiningTableRepository diningTableRepository,
                        OrderItemRepository orderItemRepository,
                        ItemModifierRepository itemModifierRepository,
                        ProductService productService,
                        UserRepository userRepository,
                        ProductRepository productRepository) {
        this.customerOrderRepository = customerOrderRepository;
        this.diningTableRepository = diningTableRepository;
        this.orderItemRepository = orderItemRepository;
        this.itemModifierRepository = itemModifierRepository;
        this.productService = productService;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
    }

    /** Resultado de la apertura de comanda: respuesta + flag de idempotencia (replay vs creación). */
    public record OpenOrderResult(OrderResponse orderResponse, boolean created) {
    }

    /**
     * Abre comanda (RF-13, RN-06, RF-12): valida mesa, estado y ausencia de comanda activa con
     * bloqueo pesimista; aplica replay idempotente por {@code clientUuid}.
     */
    @Transactional
    public OpenOrderResult openOrder(OrderRequest request, Integer authenticatedUserId, String authenticatedRole) {
        Integer userIdToUse = authenticatedUserId;
        if (request.userId() != null) {
            if (!"admin".equals(authenticatedRole)) {
                throw ApiException.forbidden("No puede asignar la comanda a otro mesonero");
            }
            userIdToUse = request.userId();
        }
        User user = userRepository.findById(userIdToUse)
                .orElseThrow(() -> ApiException.notFound("Usuario no encontrado"));

        UUID clientUuid = request.clientUuid() != null ? request.clientUuid() : UUID.randomUUID();

        CustomerOrder existing = null;
        if (request.clientUuid() != null) {
            existing = customerOrderRepository.findByClientUuid(request.clientUuid()).orElse(null);
        }
        if (existing != null) {
            boolean sameTable = existing.getTable() != null && existing.getTable().getId().equals(request.tableId());
            boolean sameUser = existing.getUser() != null && existing.getUser().getId().equals(userIdToUse);
            if (!sameTable || !sameUser) {
                throw ApiException.conflict("El identificador offline ya pertenece a otra comanda");
            }
            return new OrderService.OpenOrderResult(toResponse(existing), false);
        }

        DiningTable table = diningTableRepository.findByIdForUpdate(request.tableId())
                .orElseThrow(() -> ApiException.notFound("Mesa no encontrada"));
        if (!Boolean.TRUE.equals(table.getIsActive())) {
            throw ApiException.conflict("La mesa está inactiva");
        }
        if (table.getStatus() != TableStatus.AVAILABLE) {
            throw ApiException.conflict("La mesa no está disponible: estado actual " + table.getStatus().getCode());
        }
        if (customerOrderRepository.existsByTableIdAndStatusIn(table.getId(),
                List.of(OrderStatus.OPEN, OrderStatus.SENT))) {
            throw ApiException.conflict("La mesa ya tiene una comanda activa");
        }

        CustomerOrder order = new CustomerOrder();
        order.setClientUuid(clientUuid);
        order.setTable(table);
        order.setUser(user);
        order.setDinersCount(request.dinersCount() != null ? request.dinersCount() : 1);
        order.setClientName(request.clientName());
        order.setClientTaxId(request.clientTaxId());
        order.setStatus(OrderStatus.OPEN);
        order.setSyncStatus("SYNCED");
        CustomerOrder saved = customerOrderRepository.save(order);
        table.setStatus(TableStatus.OCCUPIED);
        diningTableRepository.save(table);
        return new OrderService.OpenOrderResult(toResponse(saved), true);
    }

    /** Lista comandas con filtros opcionales (status, tableId, userId) ordenadas por createdAt descendente. */
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrders(OrderStatus status, Integer tableId, Integer userId) {
        List<CustomerOrder> orders = customerOrderRepository.findAllByOrderByCreatedAtDesc();
        List<OrderResponse> responses = new ArrayList<>();
        for (CustomerOrder order : orders) {
            if (status != null && order.getStatus() != status) {
                continue;
            }
            if (tableId != null && (order.getTable() == null || !order.getTable().getId().equals(tableId))) {
                continue;
            }
            if (userId != null && (order.getUser() == null || !order.getUser().getId().equals(userId))) {
                continue;
            }
            responses.add(toResponse(order));
        }
        return responses;
    }

    /** Obtiene una comanda por id con ítems y modificadores. */
    @Transactional(readOnly = true)
    public OrderResponse getOrder(Integer id) {
        CustomerOrder order = customerOrderRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        return toResponse(order);
    }

    /** Obtiene la comanda activa (OPEN|SENT) de una mesa (404 si no la hay). */
    @Transactional(readOnly = true)
    public OrderResponse getActiveOrder(Integer tableId) {
        CustomerOrder order = customerOrderRepository.findByTableIdAndStatusIn(tableId,
                List.of(OrderStatus.OPEN, OrderStatus.SENT))
                .stream()
                .findFirst()
                .orElse(null);
        if (order == null) {
            throw ApiException.notFound("No hay comanda activa para la mesa indicada");
        }
        return toResponse(order);
    }

    /**
     * Aplica la transición de estado de comanda según la matriz §7.2, RN-01 y custodia RN-04.
     */
    @Transactional
    public OrderResponse applyStatusTransition(Integer id, OrderStatusUpdateRequest request, Integer userId, String role) {
        CustomerOrder order = customerOrderRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        OrderStatus from = order.getStatus();
        OrderStatus to = request.status();

        if (from == OrderStatus.PAID) {
            throw ApiException.conflict("No se puede modificar una comanda cobrada");
        }
        if (from == OrderStatus.CANCELLED) {
            throw ApiException.conflict("No se puede modificar una comanda anulada");
        }

        Set<String> allowedRoles = ORDER_TRANSITIONS.get(from) != null
                ? ORDER_TRANSITIONS.get(from).getOrDefault(to, Set.of())
                : Set.of();
        if (allowedRoles.isEmpty()) {
            throw ApiException.conflict("Transición de estado no permitida: " + from.getCode() + " → " + to.getCode());
        }
        if (!allowedRoles.contains(role)) {
            throw ApiException.forbidden("No tiene permiso para modificar esta comanda");
        }
        if (to == OrderStatus.CANCELLED && (request.reason() == null || request.reason().isBlank())) {
            throw ApiException.badRequest("El motivo de anulación es obligatorio");
        }

        List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
        if (to == OrderStatus.PREBILL || to == OrderStatus.PAID) {
            boolean hasPending = items.stream()
                    .anyMatch(item -> item.getStatus() == ItemStatus.PENDING
                            || item.getStatus() == ItemStatus.PREPARING);
            if (hasPending) {
                if (to == OrderStatus.PREBILL) {
                    throw ApiException.conflict("No se puede generar la precuenta: existen ítems pendientes o en preparación");
                }
                throw ApiException.conflict("No se puede cobrar: existen ítems pendientes o en preparación");
            }
        }
        if (to == OrderStatus.SENT) {
            boolean hasActiveItem = items.stream()
                    .anyMatch(item -> item.getStatus() != ItemStatus.CANCELLED);
            if (items.isEmpty() || !hasActiveItem) {
                throw ApiException.conflict("La comanda debe tener al menos un ítem no anulado");
            }
        }

        if (!"admin".equals(role)) {
            if ("waiter".equals(role)) {
                assertCustody(order, userId, role);
            } else if ("cashier".equals(role)) {
                boolean cashierMayOperate = OrderStatus.PREBILL.equals(order.getStatus()) || OrderStatus.PREBILL.equals(to);
                if (!cashierMayOperate) {
                    throw ApiException.forbidden("No tiene permiso para modificar esta comanda");
                }
            } else {
                throw ApiException.forbidden("No tiene permiso para modificar esta comanda");
            }
        }

        order.setStatus(to);
        DiningTable table = order.getTable();
        if (to == OrderStatus.PREBILL) {
            if (table != null) {
                table.setStatus(TableStatus.TO_BILL);
            }
        } else if (to == OrderStatus.PAID) {
            if (table != null) {
                table.setStatus(TableStatus.AVAILABLE);
            }
        } else if (to == OrderStatus.CANCELLED) {
            if (table != null) {
                table.setStatus(TableStatus.AVAILABLE);
            }
        } else if (to == OrderStatus.OPEN) {
            if (table != null) {
                table.setStatus(TableStatus.OCCUPIED);
            }
        }
        order.setSyncStatus("SYNCED");
        CustomerOrder saved = customerOrderRepository.save(order);
        return toResponse(saved);
    }

    /**
     * Añade ítem a comanda (RF-16, RN-04, RN-05): valida custodia, estado editable, producto,
     * stock online y aplica snapshot de precio/área; idempotencia por (orderId, clientUuid).
     */
    @Transactional
    public OrderItemResponse addItem(Integer orderId, OrderItemRequest request, Integer userId, String role) {
        CustomerOrder order = customerOrderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        assertCustody(order, userId, role);
        if (order.getStatus() != OrderStatus.OPEN && order.getStatus() != OrderStatus.SENT) {
            throw ApiException.conflict("La comanda no admite modificaciones en estado " + order.getStatus().getCode());
        }
        Product product = productRepository.findById(request.productId())
                .orElseThrow(() -> ApiException.notFound("Producto no encontrado"));
        if (!Boolean.TRUE.equals(product.getIsActive())) {
            throw ApiException.conflict("El producto está inactivo");
        }

        if (request.clientUuid() != null) {
            List<OrderItem> existingItems = orderItemRepository.findByOrderIdAndClientUuid(orderId, request.clientUuid());
            if (!existingItems.isEmpty()) {
                OrderItem existing = existingItems.get(0);
                return OrderItemResponse.from(existing, itemModifierRepository.findByOrderItemId(existing.getId()));
            }
        }

        if (!productService.isProductAvailable(request.productId(), request.quantity())) {
            throw ApiException.conflict("Stock insuficiente para el producto " + product.getName());
        }

        OrderItem item = new OrderItem();
        item.setClientUuid(request.clientUuid() != null ? request.clientUuid() : UUID.randomUUID());
        item.setOrder(order);
        item.setProduct(product);
        item.setQuantity(request.quantity());
        item.setUnitPrice(request.unitPrice() != null ? request.unitPrice() : product.getBasePrice());
        item.setStatus(ItemStatus.PENDING);
        item.setDestinationArea(request.destinationArea() != null ? request.destinationArea() : product.getDestinationArea());
        item.setNotes(request.notes());
        item.setIsWaste(Boolean.FALSE);
        item.setWasteQuantity(BigDecimal.ZERO);
        OrderItem saved = orderItemRepository.save(item);
        if (request.modifiers() != null) {
            for (ModifierRequest modifierRequest : request.modifiers()) {
                ItemModifier modifier = new ItemModifier();
                modifier.setOrderItem(saved);
                modifier.setModifierName(modifierRequest.modifierName());
                modifier.setAdditionalCost(modifierRequest.additionalCost() != null
                        ? modifierRequest.additionalCost()
                        : BigDecimal.ZERO);
                itemModifierRepository.save(modifier);
            }
        }
        return OrderItemResponse.from(saved, itemModifierRepository.findByOrderItemId(saved.getId()));
    }

    /**
     * Actualiza o anula un ítem de comanda (RF-17, §7.3): cantidad (disminución con motivo y
     * autorización de admin, aumento libre), notas, modificadores, entrega y anulación.
     */
    @Transactional
    public OrderItemResponse updateItem(Integer orderId, Integer itemId, OrderItemUpdateRequest request, Integer userId, String role) {
        CustomerOrder order = customerOrderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        assertCustody(order, userId, role);
        if (order.getStatus() != OrderStatus.OPEN && order.getStatus() != OrderStatus.SENT) {
            throw ApiException.conflict("La comanda no admite modificaciones en estado " + order.getStatus().getCode());
        }
        OrderItem item = orderItemRepository.findById(itemId)
                .orElseThrow(() -> ApiException.notFound("Ítem no encontrado"));
        if (item.getOrder() == null || !item.getOrder().getId().equals(orderId)) {
            throw ApiException.notFound("Ítem no encontrado");
        }

        boolean hasAnyField = request.quantity() != null
                || request.notes() != null
                || request.modifiers() != null
                || request.status() != null
                || request.reason() != null
                || request.authorizedByUserId() != null;
        if (!hasAnyField) {
            throw ApiException.badRequest("Debe indicar al menos un campo a modificar");
        }

        if (request.status() != null
                && request.status() != ItemStatus.DELIVERED
                && request.status() != ItemStatus.CANCELLED) {
            throw ApiException.conflict("Transición reservada al Módulo 4");
        }
        if (request.status() == ItemStatus.CANCELLED) {
            return cancelItem(orderId, itemId, request.reason(), request.authorizedByUserId(), userId, role);
        }
        if (request.status() == ItemStatus.DELIVERED) {
            if (item.getStatus() != ItemStatus.READY) {
                throw ApiException.conflict("Transición de estado no permitida: " + item.getStatus().getCode() + " → DELIVERED");
            }
            item.setStatus(ItemStatus.DELIVERED);
            OrderItem saved = orderItemRepository.save(item);
            return OrderItemResponse.from(saved, itemModifierRepository.findByOrderItemId(saved.getId()));
        }

        if (request.quantity() != null) {
            if (request.quantity() < item.getQuantity()) {
                boolean restricted = item.getStatus() != ItemStatus.PENDING;
                if (restricted) {
                    if (request.reason() == null || request.reason().isBlank()) {
                        throw ApiException.badRequest("El motivo es obligatorio para anular o disminuir un ítem en preparación o listo");
                    }
                    User authorizedBy = userRepository.findById(request.authorizedByUserId())
                            .orElseThrow(() -> ApiException.badRequest("La autorización debe corresponder a un administrador activo"));
                    if (!"admin".equals(authorizedBy.getRole().getName()) || !Boolean.TRUE.equals(authorizedBy.getIsActive())) {
                        throw ApiException.badRequest("La autorización debe corresponder a un administrador activo");
                    }
                    BigDecimal waste = item.getWasteQuantity() == null ? BigDecimal.ZERO : item.getWasteQuantity();
                    BigDecimal difference = BigDecimal.valueOf(item.getQuantity()).subtract(BigDecimal.valueOf(request.quantity()));
                    item.setQuantity(request.quantity());
                    item.setIsWaste(Boolean.TRUE);
                    item.setWasteQuantity(waste.add(difference));
                    item.setCancelledByUser(userRepository.findById(userId)
                            .orElseThrow(() -> ApiException.notFound("Usuario no encontrado")));
                    item.setCancelledAt(OffsetDateTime.now(ZoneOffset.UTC));
                    item.setAuthorizedByUser(authorizedBy);
                    item.setCancellationReason(request.reason());
                } else {
                    item.setQuantity(request.quantity());
                }
            } else {
                item.setQuantity(request.quantity());
            }
        }
        if (request.notes() != null) {
            item.setNotes(request.notes());
        }
        if (request.modifiers() != null) {
            itemModifierRepository.deleteByOrderItemId(item.getId());
            for (ModifierRequest modifierRequest : request.modifiers()) {
                ItemModifier modifier = new ItemModifier();
                modifier.setOrderItem(item);
                modifier.setModifierName(modifierRequest.modifierName());
                modifier.setAdditionalCost(modifierRequest.additionalCost() != null
                        ? modifierRequest.additionalCost()
                        : BigDecimal.ZERO);
                itemModifierRepository.save(modifier);
            }
        }
        OrderItem saved = orderItemRepository.save(item);
        return OrderItemResponse.from(saved, itemModifierRepository.findByOrderItemId(saved.getId()));
    }

    /**
     * Anula totalmente un ítem (DELETE /api/orders/{id}/items/{itemId}, RF-17): obliga motivo y
     * autorización de administrador cuando el ítem estaba en PREPARING/READY/DELIVERED; registra merma.
     */
    @Transactional
    public OrderItemResponse cancelItem(Integer orderId, Integer itemId, String reason,
                                        Integer authorizedByUserId, Integer userId, String role) {
        CustomerOrder order = customerOrderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        assertCustody(order, userId, role);
        if (order.getStatus() != OrderStatus.OPEN && order.getStatus() != OrderStatus.SENT) {
            throw ApiException.conflict("La comanda no admite modificaciones en estado " + order.getStatus().getCode());
        }
        OrderItem item = orderItemRepository.findById(itemId)
                .orElseThrow(() -> ApiException.notFound("Ítem no encontrado"));
        if (item.getOrder() == null || !item.getOrder().getId().equals(orderId)) {
            throw ApiException.notFound("Ítem no encontrado");
        }
        if (item.getStatus() == ItemStatus.CANCELLED) {
            throw ApiException.conflict("El ítem ya está anulado");
        }
        boolean merma = item.getStatus() != ItemStatus.PENDING;
        User cancelledBy = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Usuario no encontrado"));
        User authorizedBy = null;
        if (merma) {
            if (reason == null || reason.isBlank()) {
                throw ApiException.badRequest("El motivo es obligatorio para anular o disminuir un ítem en preparación o listo");
            }
            authorizedBy = userRepository.findById(authorizedByUserId)
                    .orElseThrow(() -> ApiException.badRequest("La autorización debe corresponder a un administrador activo"));
            if (!"admin".equals(authorizedBy.getRole().getName()) || !Boolean.TRUE.equals(authorizedBy.getIsActive())) {
                throw ApiException.badRequest("La autorización debe corresponder a un administrador activo");
            }
        }
        item.setStatus(ItemStatus.CANCELLED);
        item.setCancelledByUser(cancelledBy);
        item.setCancelledAt(OffsetDateTime.now(ZoneOffset.UTC));
        item.setAuthorizedByUser(authorizedBy);
        item.setCancellationReason(merma ? reason : null);
        item.setIsWaste(merma);
        item.setWasteQuantity(merma ? BigDecimal.valueOf(item.getQuantity()) : BigDecimal.ZERO);
        OrderItem saved = orderItemRepository.save(item);
        return OrderItemResponse.from(saved, itemModifierRepository.findByOrderItemId(saved.getId()));
    }

    /**
     * Traslada la comanda a otra mesa (RF-15): libera origen, ocupa destino; admin puede reasignar usuario.
     */
    @Transactional
    public OrderResponse transferOrder(Integer orderId, OrderTransferRequest request, Integer userId, String role) {
        CustomerOrder order = customerOrderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        assertCustody(order, userId, role);
        if (order.getStatus() != OrderStatus.OPEN && order.getStatus() != OrderStatus.SENT) {
            throw ApiException.conflict("La comanda no admite modificaciones en estado " + order.getStatus().getCode());
        }
        DiningTable targetTable = diningTableRepository.findById(request.targetTableId())
                .orElseThrow(() -> ApiException.notFound("Mesa no encontrada"));
        if (!Boolean.TRUE.equals(targetTable.getIsActive())) {
            throw ApiException.conflict("La mesa destino está inactiva");
        }
        if (targetTable.getStatus() != TableStatus.AVAILABLE) {
            throw ApiException.conflict(
                    "La mesa destino no está disponible: estado actual " + targetTable.getStatus().getCode());
        }
        if (customerOrderRepository.existsByTableIdAndStatusIn(targetTable.getId(),
                List.of(OrderStatus.OPEN, OrderStatus.SENT))) {
            throw ApiException.conflict("La mesa destino ya tiene una comanda activa");
        }
        if (request.targetTableId().equals(order.getTable().getId())) {
            throw ApiException.badRequest("La mesa destino debe ser distinta a la mesa origen");
        }
        User targetUser = order.getUser();
        if (request.targetUserId() != null) {
            if (!"admin".equals(role)) {
                throw ApiException.forbidden("Solo un administrador puede reasignar la comanda");
            }
            targetUser = userRepository.findById(request.targetUserId())
                    .orElseThrow(() -> ApiException.notFound("Usuario no encontrado"));
        }
        order.getTable().setStatus(TableStatus.AVAILABLE);
        order.setTable(targetTable);
        order.setUser(targetUser);
        targetTable.setStatus(TableStatus.OCCUPIED);
        CustomerOrder saved = customerOrderRepository.save(order);
        diningTableRepository.save(targetTable);
        return toResponse(saved);
    }

    /**
     * Fusiona la comanda origen dentro de la comanda destino (RF-15): reasigna ítems,
     * cancela origen y suma comensales.
     */
    @Transactional
    public OrderResponse mergeOrders(Integer orderId, OrderMergeRequest request, Integer userId, String role) {
        CustomerOrder source = customerOrderRepository.findById(request.sourceOrderId())
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        CustomerOrder target = customerOrderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        assertCustody(source, userId, role);
        assertCustody(target, userId, role);
        if (source.getStatus() != OrderStatus.OPEN && source.getStatus() != OrderStatus.SENT) {
            throw ApiException.conflict("La comanda no admite modificaciones en estado " + source.getStatus().getCode());
        }
        if (target.getStatus() != OrderStatus.OPEN && target.getStatus() != OrderStatus.SENT) {
            throw ApiException.conflict("La comanda no admite modificaciones en estado " + target.getStatus().getCode());
        }
        if (request.sourceOrderId().equals(orderId)) {
            throw ApiException.badRequest("No se puede fusionar una comanda consigo misma");
        }
        if (source.getTable().getId().equals(target.getTable().getId())) {
            throw ApiException.conflict("Las comandas pertenecen a la misma mesa");
        }
        List<OrderItem> sourceItems = orderItemRepository.findByOrderId(source.getId());
        List<OrderItem> targetItems = orderItemRepository.findByOrderId(target.getId());
        Set<UUID> targetItemClientUuids = new HashSet<>();
        for (OrderItem targetItem : targetItems) {
            targetItemClientUuids.add(targetItem.getClientUuid());
        }
        for (OrderItem sourceItem : sourceItems) {
            if (targetItemClientUuids.contains(sourceItem.getClientUuid())) {
                throw ApiException.conflict("Conflicto de ítems duplicados al fusionar");
            }
        }
        for (OrderItem sourceItem : sourceItems) {
            sourceItem.setOrder(target);
            orderItemRepository.save(sourceItem);
        }
        source.setStatus(OrderStatus.CANCELLED);
        source.setSyncStatus("SYNCED");
        CustomerOrder savedSource = customerOrderRepository.save(source);
        savedSource.getTable().setStatus(TableStatus.AVAILABLE);
        customerOrderRepository.save(savedSource);
        Integer dinersCount = (target.getDinersCount() == null ? 1 : target.getDinersCount())
                + (savedSource.getDinersCount() == null ? 1 : savedSource.getDinersCount());
        target.setDinersCount(dinersCount);
        CustomerOrder savedTarget = customerOrderRepository.save(target);
        return toResponse(savedTarget);
    }

    /** Custodia de comanda (RN-04, RF-14): admin exempto; waiter dueño; cashier sobre precuenta. */
    public void assertCustody(CustomerOrder order, Integer userId, String role) {
        if ("admin".equals(role)) {
            return;
        }
        if ("waiter".equals(role)) {
            if (order.getUser() == null || order.getUser().getId() == null
                    || !order.getUser().getId().equals(userId)) {
                throw ApiException.forbidden("No tiene permiso para modificar esta comanda");
            }
            return;
        }
        if ("cashier".equals(role)) {
            if (order.getStatus() != OrderStatus.PREBILL) {
                throw ApiException.forbidden("No tiene permiso para modificar esta comanda");
            }
            return;
        }
        throw ApiException.forbidden("No tiene permiso para modificar esta comanda");
    }

    private CustomerOrder findOrder(Integer id) {
        return customerOrderRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
    }

    private OrderResponse toResponse(CustomerOrder order) {
        List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
        Map<Integer, List<ItemModifier>> modifiersByItemId = new HashMap<>();
        for (OrderItem item : items) {
            modifiersByItemId.put(item.getId(), itemModifierRepository.findByOrderItemId(item.getId()));
        }
        return OrderResponse.from(order, items, modifiersByItemId);
    }
}
