package com.simesa.backend.service;

import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.dto.ModifierRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.OrderSyncConflict;
import com.simesa.backend.dto.OrderSyncItem;
import com.simesa.backend.dto.OrderSyncOrder;
import com.simesa.backend.dto.StockAlert;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.ItemModifierRepository;
import com.simesa.backend.repository.OrderItemRepository;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Aplica un payload de comanda individual dentro de su propia transacción {@code REQUIRES_NEW}
 * (CH-M03-08, §6.3): idempotencia por {@code clientUuid}, LWW por {@code updatedAt}, restricciones
 * de estado y generación de conflictos.
 * <p>
 * (M4) Doctrina offline ({@code MODULO4_BACKEND_SPEC.md §6.5}): sin reservas y sin validación
 * de stock (RN-05: saldos negativos transitorios); rechazo de las transiciones de despacho
 * {@code PREPARING/READY} de los lotes de cliente (exclusivas del área de cocina, KDS online
 * de LAN) y sellado de {@code sentAt} con el reloj del servidor al aplicar comandas que quedan
 * en {@code SENT} (§11.4).
 */
@Service
public class OrderSyncApplier {

    private final CustomerOrderRepository customerOrderRepository;
    private final DiningTableRepository diningTableRepository;
    private final OrderItemRepository orderItemRepository;
    private final ItemModifierRepository itemModifierRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final UserRepository userRepository;

    public OrderSyncApplier(CustomerOrderRepository customerOrderRepository,
                            DiningTableRepository diningTableRepository,
                            OrderItemRepository orderItemRepository,
                            ItemModifierRepository itemModifierRepository,
                            ProductRepository productRepository,
                            ProductService productService,
                            UserRepository userRepository) {
        this.customerOrderRepository = customerOrderRepository;
        this.diningTableRepository = diningTableRepository;
        this.orderItemRepository = orderItemRepository;
        this.itemModifierRepository = itemModifierRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.userRepository = userRepository;
    }

    /** Resultado de aplicar un payload de comanda dentro del lote. */
    public record Outcome(OrderResponse serverOrder, OrderSyncConflict conflict, boolean applied, List<StockAlert> stockAlerts) {

        public static Outcome applied(OrderResponse serverOrder, List<StockAlert> stockAlerts) {
            return new Outcome(serverOrder, null, true, stockAlerts);
        }

        public static Outcome conflict(OrderSyncConflict conflict) {
            return new Outcome(null, conflict, false, List.of());
        }
    }

    /**
     * Aplica un payload de comanda: creación o actualización (LWW) según existencia de la comanda.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Outcome apply(OrderSyncOrder payload, Integer userId, String role) {
        CustomerOrder server = customerOrderRepository.findByClientUuid(payload.clientUuid()).orElse(null);
        if (server == null) {
            return createOrder(payload, userId, role);
        }
        return updateOrder(payload, server, userId, role);
    }

    private Outcome createOrder(OrderSyncOrder payload, Integer userId, String role) {
        DiningTable table = diningTableRepository.findById(payload.tableId()).orElse(null);
        if (table == null) {
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, "NOT_FOUND",
                    "Mesa, usuario o producto no encontrado", null));
        }
        User user = userRepository.findById(payload.userId()).orElse(null);
        if (user == null) {
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, "NOT_FOUND",
                    "Mesa, usuario o producto no encontrado", null));
        }
        if (!"admin".equals(role) && !user.getId().equals(userId)) {
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, "CUSTODY_DENIED",
                    "No tiene permiso para modificar esta comanda", null));
        }
        if (!Boolean.TRUE.equals(table.getIsActive()) || table.getStatus() != TableStatus.AVAILABLE) {
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, "TABLE_NOT_AVAILABLE",
                    "La mesa no está disponible: estado actual " + table.getStatus().getCode(), null));
        }
        if (customerOrderRepository.existsByTableIdAndStatusIn(table.getId(),
                List.of(OrderStatus.OPEN, OrderStatus.SENT))) {
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, "TABLE_OCCUPIED",
                    "La mesa ya tiene una comanda activa", null));
        }
        if (payload.status() != OrderStatus.OPEN && payload.status() != OrderStatus.SENT) {
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, "VALIDATION_ERROR",
                    "Estado no permitido en creación offline: " + payload.status(), null));
        }
        // (M4) Rechazo de estados de despacho en lotes de cliente (§6.5.2): los mesoneros no
        // pueden auto-avanzar ítems — PREPARING/READY son transición exclusiva del área de
        // cocina (literal M4, antes «Transición reservada al Módulo 4», §11.18) y la prohibición
        // M3 de crear ítems DELIVERED offline se mantiene con el mismo código. Se valida todo el
        // lote de ítems ANTES de escribir la comanda (Y-50: comanda sin escribir).
        for (OrderSyncItem itemPayload : payload.items()) {
            if (itemPayload.status() != ItemStatus.PENDING && itemPayload.status() != ItemStatus.CANCELLED) {
                return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), itemPayload.clientUuid(),
                        "INVALID_TRANSITION", "Transición exclusiva del área de cocina", null));
            }
        }

        CustomerOrder newOrder = new CustomerOrder();
        newOrder.setClientUuid(payload.clientUuid());
        newOrder.setTable(table);
        newOrder.setUser(user);
        newOrder.setDinersCount(payload.dinersCount());
        newOrder.setClientName(payload.clientName());
        newOrder.setClientTaxId(payload.clientTaxId());
        newOrder.setStatus(payload.status());
        // (M4) Sello del servidor al aplicar una creación que llega ya en SENT (§6.5.3 / §11.4):
        // la cola FIFO del KDS debe ser total y determinista también con comandas offline.
        // Sin reservas y sin validación de stock (RN-05 offline).
        if (payload.status() == OrderStatus.SENT) {
            newOrder.setSentAt(OffsetDateTime.now(ZoneOffset.UTC));
        }
        newOrder.setSyncStatus("SYNCED");
        CustomerOrder savedOrder = customerOrderRepository.save(newOrder);
        table.setStatus(TableStatus.OCCUPIED);
        diningTableRepository.save(table);

        List<OrderItem> items = new ArrayList<>();
        List<StockAlert> stockAlerts = new ArrayList<>();
        for (OrderSyncItem itemPayload : payload.items()) {
            Product product = productRepository.findById(itemPayload.productId()).orElse(null);
            if (product == null) {
                return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), itemPayload.clientUuid(), "NOT_FOUND",
                        "Mesa, usuario o producto no encontrado", null));
            }
            if (!Boolean.TRUE.equals(product.getIsActive())) {
                return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), itemPayload.clientUuid(), "VALIDATION_ERROR",
                        "El producto está inactivo", null));
            }
            OrderItem item = new OrderItem();
            item.setClientUuid(itemPayload.clientUuid());
            item.setOrder(savedOrder);
            item.setProduct(product);
            item.setQuantity(itemPayload.quantity());
            item.setUnitPrice(itemPayload.unitPrice() != null ? itemPayload.unitPrice() : product.getBasePrice());
            item.setStatus(itemPayload.status());
            item.setDestinationArea(itemPayload.destinationArea() != null ? itemPayload.destinationArea() : product.getDestinationArea());
            item.setNotes(itemPayload.notes());
            item.setIsWaste(Boolean.FALSE);
            item.setWasteQuantity(BigDecimal.ZERO);
            OrderItem savedItem = orderItemRepository.save(item);
            if (itemPayload.modifiers() != null) {
                for (ModifierRequest modifierRequest : itemPayload.modifiers()) {
                    ItemModifier modifier = new ItemModifier();
                    modifier.setOrderItem(savedItem);
                    modifier.setModifierName(modifierRequest.modifierName());
                    modifier.setAdditionalCost(modifierRequest.additionalCost() != null
                            ? modifierRequest.additionalCost()
                            : BigDecimal.ZERO);
                    itemModifierRepository.save(modifier);
                }
            }
            items.add(savedItem);
            BigDecimal available = product.getStockCurrent() == null ? BigDecimal.ZERO : product.getStockCurrent();
            if (!productService.isProductAvailable(product.getId(), itemPayload.quantity())) {
                stockAlerts.add(new StockAlert(payload.clientUuid(), product.getId(), product.getName(),
                        BigDecimal.valueOf(itemPayload.quantity()), available, "Stock insuficiente: se aceptó la comanda offline"));
            }
        }
        Map<Integer, List<ItemModifier>> modifiersByItemId = new HashMap<>();
        for (OrderItem item : items) {
            modifiersByItemId.put(item.getId(), itemModifierRepository.findByOrderItemId(item.getId()));
        }
        return Outcome.applied(OrderResponse.from(savedOrder, items, modifiersByItemId), stockAlerts);
    }

    private Outcome updateOrder(OrderSyncOrder payload, CustomerOrder server, Integer userId, String role) {
        if (!payload.updatedAt().isAfter(server.getUpdatedAt())) {
            String type = payload.updatedAt().isEqual(server.getUpdatedAt()) ? "STALE" : "SERVER_NEWER";
            String message = "SERVER_NEWER".equals(type)
                    ? "La comanda fue modificada en el servidor después del cambio local"
                    : "El cambio local es idéntico o anterior al del servidor; no se aplicó";
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, type, message, server.getUpdatedAt()));
        }
        OrderStatus from = server.getStatus();
        OrderStatus to = payload.status();
        if (!"admin".equals(role) && (server.getUser() == null || !server.getUser().getId().equals(userId))) {
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, "CUSTODY_DENIED",
                    "No tiene permiso para modificar esta comanda", server.getUpdatedAt()));
        }
        Set<String> allowedRoles = OrderService.ORDER_TRANSITIONS.get(from) != null
                ? OrderService.ORDER_TRANSITIONS.get(from).getOrDefault(to, Set.of())
                : Set.of();
        if (allowedRoles.isEmpty() || !allowedRoles.contains(role)) {
            return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), null, "INVALID_TRANSITION",
                    "Transición de estado no permitida: " + from.getCode() + " → " + to.getCode(), server.getUpdatedAt()));
        }
        // (M4) Los lotes de cliente no pueden auto-avanzar ítems de despacho (§6.5.2): PREPARING/READY
        // son transición exclusiva del área de cocina (KDS online de LAN), con el literal M4
        // (antes «Transición reservada al Módulo 4», §11.18). Se rechaza antes de mutar el
        // servidor (Y-51: servidor sin cambios). La actualización offline a DELIVERED/CANCELLED
        // del comportamiento M3 se mantiene.
        for (OrderSyncItem itemPayload : payload.items()) {
            if (itemPayload.status() == ItemStatus.PREPARING || itemPayload.status() == ItemStatus.READY) {
                return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), itemPayload.clientUuid(),
                        "INVALID_TRANSITION", "Transición exclusiva del área de cocina", server.getUpdatedAt()));
            }
        }

        server.setStatus(to);
        // (M4) Sello del servidor al aplicar una actualización que deja la comanda en SENT
        // (§6.5.3 / §11.4): sin reservas y sin validación de stock (RN-05 offline).
        if (to == OrderStatus.SENT) {
            server.setSentAt(OffsetDateTime.now(ZoneOffset.UTC));
        }
        server.setDinersCount(payload.dinersCount());
        server.setClientName(payload.clientName());
        server.setClientTaxId(payload.clientTaxId());
        server.setSyncStatus("SYNCED");
        CustomerOrder saved = customerOrderRepository.save(server);
        DiningTable table = saved.getTable();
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

        List<OrderItem> items = new ArrayList<>();
        List<StockAlert> stockAlerts = new ArrayList<>();
        for (OrderSyncItem itemPayload : payload.items()) {
            OrderItem existing = orderItemRepository.findByOrderIdAndClientUuid(saved.getId(), itemPayload.clientUuid())
                    .stream()
                    .findFirst()
                    .orElse(null);
            OrderItem item;
            if (existing != null) {
                existing.setQuantity(itemPayload.quantity());
                if (itemPayload.unitPrice() != null) {
                    existing.setUnitPrice(itemPayload.unitPrice());
                }
                existing.setDestinationArea(itemPayload.destinationArea() != null
                        ? itemPayload.destinationArea()
                        : existing.getProduct().getDestinationArea());
                existing.setNotes(itemPayload.notes());
                existing.setStatus(itemPayload.status());
                itemModifierRepository.deleteByOrderItemId(existing.getId());
                if (itemPayload.modifiers() != null) {
                    for (ModifierRequest modifierRequest : itemPayload.modifiers()) {
                        ItemModifier modifier = new ItemModifier();
                        modifier.setOrderItem(existing);
                        modifier.setModifierName(modifierRequest.modifierName());
                        modifier.setAdditionalCost(modifierRequest.additionalCost() != null
                                ? modifierRequest.additionalCost()
                                : BigDecimal.ZERO);
                        itemModifierRepository.save(modifier);
                    }
                }
                item = orderItemRepository.save(existing);
            } else {
                Product product = productRepository.findById(itemPayload.productId()).orElse(null);
                if (product == null) {
                    return Outcome.conflict(new OrderSyncConflict(payload.clientUuid(), itemPayload.clientUuid(), "NOT_FOUND",
                            "Mesa, usuario o producto no encontrado", server.getUpdatedAt()));
                }
                item = new OrderItem();
                item.setClientUuid(itemPayload.clientUuid());
                item.setOrder(saved);
                item.setProduct(product);
                item.setQuantity(itemPayload.quantity());
                item.setUnitPrice(itemPayload.unitPrice() != null ? itemPayload.unitPrice() : product.getBasePrice());
                item.setStatus(itemPayload.status());
                item.setDestinationArea(itemPayload.destinationArea() != null ? itemPayload.destinationArea() : product.getDestinationArea());
                item.setNotes(itemPayload.notes());
                item.setIsWaste(Boolean.FALSE);
                item.setWasteQuantity(BigDecimal.ZERO);
                item = orderItemRepository.save(item);
                if (itemPayload.modifiers() != null) {
                    for (ModifierRequest modifierRequest : itemPayload.modifiers()) {
                        ItemModifier modifier = new ItemModifier();
                        modifier.setOrderItem(item);
                        modifier.setModifierName(modifierRequest.modifierName());
                        modifier.setAdditionalCost(modifierRequest.additionalCost() != null
                                ? modifierRequest.additionalCost()
                                : BigDecimal.ZERO);
                        itemModifierRepository.save(modifier);
                    }
                }
            }
            items.add(item);
            BigDecimal available = item.getProduct().getStockCurrent() == null
                    ? BigDecimal.ZERO
                    : item.getProduct().getStockCurrent();
            if (!productService.isProductAvailable(item.getProduct().getId(), item.getQuantity())) {
                stockAlerts.add(new StockAlert(payload.clientUuid(), item.getProduct().getId(),
                        item.getProduct().getName(), BigDecimal.valueOf(item.getQuantity()),
                        available, "Stock insuficiente: se aceptó la comanda offline"));
            }
        }
        Map<Integer, List<ItemModifier>> modifiersByItemId = new HashMap<>();
        for (OrderItem item : items) {
            modifiersByItemId.put(item.getId(), itemModifierRepository.findByOrderItemId(item.getId()));
        }
        return Outcome.applied(OrderResponse.from(saved, items, modifiersByItemId), stockAlerts);
    }
}
