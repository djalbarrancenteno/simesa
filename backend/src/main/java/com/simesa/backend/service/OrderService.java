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
import com.simesa.backend.model.InventoryAdjustment;
import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.SupplyReservation;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.InventoryAdjustmentRepository;
import com.simesa.backend.repository.ItemModifierRepository;
import com.simesa.backend.repository.OrderItemRepository;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.RecipeRepository;
import com.simesa.backend.repository.SupplyRepository;
import com.simesa.backend.repository.SupplyReservationRepository;
import com.simesa.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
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
 * <p>
 * (M4) Despacho a cocina y barra (RF-18, RF-19, RF-20, RF-28, RF-29,
 * {@code MODULO4_BACKEND_SPEC.md §§4.4, §6, §7}): la transmisión {@code OPEN→SENT} valida
 * stock con reservas y sella {@code sentAt}; el rol {@code kitchen} ejecuta las transiciones
 * {@code PENDING→PREPARING} (deducción de existencias + liberación de reservas) y
 * {@code PREPARING→READY}; la merma se materializa en {@code inventory_adjustments}
 * como auditoría pura (sin doble descuento, §11.8).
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
    private final SupplyRepository supplyRepository;
    private final RecipeRepository recipeRepository;
    private final SupplyReservationRepository supplyReservationRepository;
    private final InventoryAdjustmentRepository inventoryAdjustmentRepository;

    public OrderService(CustomerOrderRepository customerOrderRepository,
                        DiningTableRepository diningTableRepository,
                        OrderItemRepository orderItemRepository,
                        ItemModifierRepository itemModifierRepository,
                        ProductService productService,
                        UserRepository userRepository,
                        ProductRepository productRepository,
                        SupplyRepository supplyRepository,
                        RecipeRepository recipeRepository,
                        SupplyReservationRepository supplyReservationRepository,
                        InventoryAdjustmentRepository inventoryAdjustmentRepository) {
        this.customerOrderRepository = customerOrderRepository;
        this.diningTableRepository = diningTableRepository;
        this.orderItemRepository = orderItemRepository;
        this.itemModifierRepository = itemModifierRepository;
        this.productService = productService;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.supplyRepository = supplyRepository;
        this.recipeRepository = recipeRepository;
        this.supplyReservationRepository = supplyReservationRepository;
        this.inventoryAdjustmentRepository = inventoryAdjustmentRepository;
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
     * <p>
     * (M5 §7.2) <b>Derogación de {@code PAID} vía PATCH:</b> este punto de entrada es la
     * ruta exclusiva de {@code PATCH /api/orders/{id}/status}; con {@code target = PAID}
     * responde 409 {@code "El cobro de la comanda se realiza mediante el registro de
     * pagos"} para CUALQUIER rol (RF-24: todo cobro genera comprobante correlativo).
     * El único escritor de {@code PAID} es {@code InvoiceService.collectPayment}, que
     * entra por la sobrecarga {@link #applyStatusTransition(Integer, OrderStatus,
     * Integer, String, String)} (sin guard) — el guard vive solo en la ruta PATCH y no
     * afecta al cobro interno.
     * <p>
     * (M4) Efectos colaterales ({@code MODULO4_BACKEND_SPEC.md §4.4.1 / §7.2}): la transmisión
     * {@code OPEN→SENT} valida el stock de los ítems {@code PENDING} (409 antes de escribir
     * nada), crea las reservas de los compuestos y sella {@code sentAt} en la misma transacción;
     * la anulación libera todas las reservas del pedido (sin filas de merma automáticas, §11.20).
     */
    @Transactional
    public OrderResponse applyStatusTransition(Integer id, OrderStatusUpdateRequest request, Integer userId, String role) {
        // (M5 §7.2) Guard de derogación: solo en la ruta PATCH; el cobro de InvoiceService
        // usa la sobrecarga por enum y no pasa por aquí.
        if (request.status() == OrderStatus.PAID) {
            throw ApiException.conflict("El cobro de la comanda se realiza mediante el registro de pagos");
        }
        return applyStatusTransitionInternal(id, request, userId, role);
    }

    /**
     * (M5 §4.4.4 regla 5) Punto de entrada de la transición para el cobro del Módulo 5:
     * {@code InvoiceService.collectPayment} delega aquí la escritura de estado
     * {@code PREBILL→PAID} (único punto de escritura de estado, doctrina M3 §7.4), que
     * también libera la mesa {@code TO_BILL→AVAILABLE} (RN-06) y revalida RN-01/matriz.
     * Esta sobrecarga NO aplica el guard de derogación del PATCH (§7.2): si lo hiciera,
     * el propio cobro quedaría bloqueado.
     */
    @Transactional
    public OrderResponse applyStatusTransition(Integer id, OrderStatus target, Integer userId, String role, String reason) {
        return applyStatusTransitionInternal(id, new OrderStatusUpdateRequest(target, reason), userId, role);
    }

    /**
     * Implementación interna de la transición (matriz §7.2, RN-01, custodia, efectos de mesa).
     * Ambos puntos de entrada (PATCH con guard y sobrecarga del cobro) delegan aquí.
     */
    @Transactional
    OrderResponse applyStatusTransitionInternal(Integer id, OrderStatusUpdateRequest request, Integer userId, String role) {
        // (Fix seguridad H2) Bloqueo pesimista de la comanda en la transmisión OPEN→SENT:
        // cierra la ventana de carrera entre transmisiones/validaciones concurrentes del mismo
        // pedido (check-then-act sobre stock y reservas), con el patrón ya existente del
        // proyecto (hallazgo seguridad H2, revisión de la Fase 4.1; spec §4.4.1 / §6).
        CustomerOrder order = customerOrderRepository.findByIdForUpdate(id)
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

        // (M4) Transmisión OPEN→SENT (RF-19, §4.4.1): primero se valida TODO el stock de los
        // ítems PENDING (409 sin escritura parcial: el estado sigue OPEN, sentAt sigue null y
        // no se crea ninguna fila de reserva), luego se insertan las reservas de los compuestos.
        if (to == OrderStatus.SENT) {
            validateStockForTransmission(items);
            for (OrderItem pendingItem : pendingItemsSorted(items)) {
                createReservationsForItem(pendingItem);
            }
        }
        // (M4) Anulación de comanda: libera todas las reservas del pedido (§4.4.1 / §7.2).
        if (to == OrderStatus.CANCELLED) {
            supplyReservationRepository.deleteByOrderId(order.getId());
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
        // (M4) Sello UTC de la transmisión (RF-19 «registrando la hora de emisión», §2.4):
        // en la misma transacción que las reservas; se re-sella en cada reenvío tras una
        // reversión PREBILL→OPEN (FIFO = última transmisión, §11.16).
        if (to == OrderStatus.SENT) {
            order.setSentAt(OffsetDateTime.now(ZoneOffset.UTC));
        }
        order.setSyncStatus("SYNCED");
        CustomerOrder saved = customerOrderRepository.save(order);
        return toResponse(saved);
    }

    /**
     * Añade ítem a comanda (RF-16, RN-04, RN-05): valida custodia, estado editable, producto,
     * stock online y aplica snapshot de precio/área; idempotencia por (orderId, clientUuid).
     * <p>
     * (M4) Adición tardía sobre comanda {@code SENT} (§4.4.2 / §6.2): la disponibilidad ya
     * descuenta las reservas activas ({@code ProductService.isProductAvailable}, §6.3) y tras
     * crear el ítem se generan sus reservas con el mismo mecanismo de la transmisión.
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
        // (M4) Sobre comanda SENT se crean las reservas del ítem nuevo (§4.4.2 / §6.2);
        // sobre comanda OPEN no hay transmisión y no se reserva (comportamiento M3).
        if (order.getStatus() == OrderStatus.SENT) {
            createReservationsForItem(saved);
        }
        return OrderItemResponse.from(saved, itemModifierRepository.findByOrderItemId(saved.getId()));
    }

    /**
     * Actualiza o anula un ítem de comanda (RF-17, §7.3): cantidad (disminución con motivo y
     * autorización de admin, aumento libre), notas, modificadores, entrega y anulación.
     * <p>
     * (M4) Rama de despacho ({@code MODULO4_BACKEND_SPEC.md §4.4.3 / §7.4}): el rol
     * {@code kitchen} — exento de custodia RN-04 — solo puede enviar
     * {@code {"status":"PREPARING"|"READY"}} sobre comanda {@code SENT}; {@code admin} puede
     * ejecutarlas en modo «solo status»; {@code waiter} (y cualquier rol no-cocina que
     * alcance el servicio) recibe 409 «Transición reservada al área de cocina» (§11.14/§11.18).
     * <p>
     * (Fix seguridad H3) En la disminución restringida, un {@code authorizedByUserId} ausente
     * responde 400 con el literal del contrato en lugar del 500 de Spring Data.
     */
    @Transactional
    public OrderItemResponse updateItem(Integer orderId, Integer itemId, OrderItemUpdateRequest request, Integer userId, String role) {
        CustomerOrder order = customerOrderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));

        // (M4) Rama del rol kitchen: no pasa por assertCustody (RN-04) ni por el guard editable
        // genérico; impone su propia matriz (§7.4) y exige comanda SENT (§11.15).
        if ("kitchen".equals(role)) {
            return updateItemAsKitchen(order, orderId, itemId, request);
        }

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

        // (M4) Transiciones de despacho PREPARING/READY (§4.4.3): exclusivas de cocina.
        if (request.status() == ItemStatus.PREPARING || request.status() == ItemStatus.READY) {
            if (!"admin".equals(role)) {
                // Literal M4 actualizado (antes «Transición reservada al Módulo 4», §11.18).
                throw ApiException.conflict("Transición reservada al área de cocina");
            }
            if (hasFieldsOtherThanStatus(request)) {
                throw ApiException.badRequest("La transición de despacho solo admite el campo status");
            }
            if (order.getStatus() != OrderStatus.SENT) {
                throw ApiException.conflict("La transición de despacho requiere una comanda en estado SENT");
            }
            // (Fix seguridad H1-b) La rama admin-despacho llega aquí con la lectura general sin
            // bloqueo (línea del findById compartida con las rutas de waiter): se relee el ítem
            // con bloqueo pesimista para cerrar la misma ventana TOCTOU del hallazgo H1 antes
            // de la deducción (spec §7.4: admin también ejecuta despacho; mismo patrón que
            // updateItemAsKitchen). El guard de estado y la mutación de applyDispatchTransition
            // operan sobre ESTA instancia bloqueada.
            OrderItem lockedItem = orderItemRepository.findByIdForUpdate(itemId)
                    .orElseThrow(() -> ApiException.notFound("Ítem no encontrado"));
            return applyDispatchTransition(lockedItem, request.status());
        }
        if (request.status() != null
                && request.status() != ItemStatus.DELIVERED
                && request.status() != ItemStatus.CANCELLED) {
            // Único estado restante: PENDING, destino de ninguna transición del endpoint (§7.3).
            throw ApiException.conflict("Transición de estado no permitida: " + item.getStatus().getCode()
                    + " → " + request.status().getCode());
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
                    // (Fix seguridad H3) Guard de nulidad: sin él, findById(null) lanza
                    // InvalidDataAccessApiUsageException y el API responde 500; el contrato
                    // exige 400 con el literal existente. Solo en la disminución restringida:
                    // la ruta libre de ítems PENDING no usa authorizedByUserId.
                    if (request.authorizedByUserId() == null) {
                        throw ApiException.badRequest("La autorización debe corresponder a un administrador activo");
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
                    // (M4) Merma materializada por delta (RF-17/RF-29, §4.4.5 / §11.8): filas de
                    // auditoría pura por línea de receta, SIN descuento adicional de stock.
                    recordWasteAdjustments(item, authorizedBy, difference);
                } else {
                    item.setQuantity(request.quantity());
                    // (M4) Disminución de ítem PENDING con filas: recalculo sin validación
                    // (la demanda nunca sube, §4.4.5 / §6.2).
                    recalculateReservationsForQuantity(item, request.quantity(), false);
                }
            } else if (request.quantity() > item.getQuantity()) {
                // (M4) Aumento: si el ítem tiene filas, se valida la disponibilidad excluyendo
                // las filas propias (idempotencia, §6.3/§11.19) ⇒ 409 sin escritura; luego se
                // recalculan las filas al nuevo valor. Ítems sin filas: aumento libre de M3.
                item.setQuantity(request.quantity());
                recalculateReservationsForQuantity(item, request.quantity(), true);
            } else {
                item.setQuantity(request.quantity());
            }
        }
        if (request.notes() != null) {
            item.setNotes(request.notes());
        }
        // (Fix auditoría C-1 / M3 §4.4.7) Reemplazo de modificadores SOLO cuando el campo viene
        // presente en el request; con el centinela restaurado (null = no tocar), un update
        // parcial de notas/cantidad sin modifiers ya NO borra los modificadores existentes.
        // La lista vacía explícita [] sí es presencia y reemplaza por vacío. La ruta kitchen
        // nunca llega aquí: el guard de campos ajenos la excluye antes (§7.4 fila 3).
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
     * <p>
     * (M4) Efectos ({@code MODULO4_BACKEND_SPEC.md §4.4.4 / §6.2}): ítem {@code PENDING} ⇒
     * libera sus filas de reserva (RF-17 «se liberará el stock reservado»); estado previo
     * ≠ {@code PENDING} ⇒ materializa la merma en {@code inventory_adjustments}
     * (auditoría pura, sin doble descuento, §11.8).
     * <p>
     * (Fix seguridad H3) En la ruta de merma, un {@code authorizedByUserId} ausente responde
     * 400 con el literal del contrato («La autorización debe corresponder a un administrador
     * activo») en lugar del 500 de Spring Data por {@code findById(null)}.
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
            // (Fix seguridad H3) Guard de nulidad: sin él, findById(null) lanza
            // InvalidDataAccessApiUsageException y el API responde 500; el contrato exige 400
            // con el literal existente. Solo en la ruta de merma: en la ruta libre de ítems
            // PENDING el parámetro no se usa.
            if (authorizedByUserId == null) {
                throw ApiException.badRequest("La autorización debe corresponder a un administrador activo");
            }
            authorizedBy = userRepository.findById(authorizedByUserId)
                    .orElseThrow(() -> ApiException.badRequest("La autorización debe corresponder a un administrador activo"));
            if (!"admin".equals(authorizedBy.getRole().getName()) || !Boolean.TRUE.equals(authorizedBy.getIsActive())) {
                throw ApiException.badRequest("La autorización debe corresponder a un administrador activo");
            }
        } else {
            // (M4) Ítem aún Pendiente de una comanda transmitida: se libera el stock reservado
            // (RF-17, §4.4.4 regla 1 / §6.2). El borrado es físico (§11.7) e inofensivo si el
            // ítem no tenía filas (comanda OPEN).
            supplyReservationRepository.deleteByOrderItemId(item.getId());
        }
        item.setStatus(ItemStatus.CANCELLED);
        item.setCancelledByUser(cancelledBy);
        item.setCancelledAt(OffsetDateTime.now(ZoneOffset.UTC));
        item.setAuthorizedByUser(authorizedBy);
        item.setCancellationReason(merma ? reason : null);
        item.setIsWaste(merma);
        item.setWasteQuantity(merma ? BigDecimal.valueOf(item.getQuantity()) : BigDecimal.ZERO);
        // (M4) Merma materializada (RF-17/RF-29, §4.4.4 regla 2 / §11.8): una fila de
        // auditoría pura por línea de receta del compuesto; los insumos ya fueron deducidos
        // al pasar el ítem a PREPARING, por lo que NO se descuenta stock adicional.
        if (merma) {
            recordWasteAdjustments(item, authorizedBy, BigDecimal.valueOf(item.getQuantity()));
        }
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

    // -------------------------------------------------------------------------
    // (M4) Despacho a cocina y barra: matriz kitchen, deducción RF-28 y merma RF-17/RF-29.
    // Trazabilidad: MODULO4_BACKEND_SPEC.md §§4.4, §6, §7.
    // -------------------------------------------------------------------------

    /**
     * (M4) Matriz del rol {@code kitchen} (§4.4.3 / §7.4): solo el cuerpo
     * {@code {"status":"PREPARING"|"READY"}} sobre un ítem de la comanda y con la comanda en
     * {@code SENT} (§11.15). Cualquier otro campo junto al estado, {@code DELIVERED},
     * {@code CANCELLED} o campos ajenos sin estado de despacho ⇒ 403. Exento de custodia
     * (RN-04): la cocina no es custodia, opera ítems transmitidos.
     * <p>
     * (Fix seguridad H1) El ítem se lee con bloqueo pesimista ({@code findByIdForUpdate}):
     * dos pantallas KDS concurrentes sobre el mismo ítem no pueden leer ambas {@code PENDING}
     * y deducir stock por duplicado (carrera TOCTOU del check-then-act). Scope mínimo del
     * hallazgo: solo la ruta de cocina, donde ocurre la deducción; las rutas de waiter
     * (updateItem/cancelItem normales) no deducen stock y mantienen la lectura sin bloqueo.
     */
    private OrderItemResponse updateItemAsKitchen(CustomerOrder order, Integer orderId, Integer itemId,
                                                  OrderItemUpdateRequest request) {
        // (Fix seguridad H1) Lectura con bloqueo pesimista: serializa las transiciones de
        // despacho concurrentes sobre el mismo ítem (patrón del proyecto, hallazgo H1).
        OrderItem item = orderItemRepository.findByIdForUpdate(itemId)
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
        if (request.status() != ItemStatus.PREPARING && request.status() != ItemStatus.READY) {
            // DELIVERED/CANCELLED o request sin estado de despacho: fuera del alcance de cocina (§7.4 filas 4 y 5).
            throw ApiException.forbidden("El rol de cocina solo puede actualizar el estado de preparación");
        }
        if (hasFieldsOtherThanStatus(request)) {
            // El estado de despacho no admite ningún otro campo (§7.4 fila 3).
            throw ApiException.forbidden("El rol de cocina solo puede actualizar el estado de preparación");
        }
        if (order.getStatus() != OrderStatus.SENT) {
            // Un ítem de una comanda no transmitida no aparece en el KDS ni tiene reservas (§11.15).
            throw ApiException.conflict("La transición de despacho requiere una comanda en estado SENT");
        }
        return applyDispatchTransition(item, request.status());
    }

    /**
     * (M4) ¿El request trae campos ajenos al estado de despacho? (§4.4.3 matriz / §7.4 fila 3).
     * <p>
     * (Fix auditoría C-1) {@code modifiers} conserva su centinela de presencia (el DTO ya no
     * normaliza {@code null}): cuenta como campo ajeno tanto si trae contenido como si es una
     * lista vacía explícita — kitchen con {@code {"status":...,"modifiers":[]}} recibe el 403
     * de la fila 3 de §7.4 (antes {@code []} se trataba como «no campo»).
     */
    private boolean hasFieldsOtherThanStatus(OrderItemUpdateRequest request) {
        return request.quantity() != null
                || request.notes() != null
                || request.reason() != null
                || request.authorizedByUserId() != null
                || request.modifiers() != null;
    }

    /**
     * (M4) Transición de despacho (§7.3): {@code PENDING→PREPARING} deduce existencias (RF-28)
     * y libera las reservas del ítem; {@code PREPARING→READY} solo cambia el estado (la
     * deducción ocurre una sola vez, al iniciar la preparación). Ambas en la misma transacción
     * que el cambio de estado (§7.5 atomicidad). El guard de origen ({@code PENDING} para
     * PREPARING, {@code PREPARING} para READY) hace la deducción idempotente por construcción
     * (§7.4).
     */
    private OrderItemResponse applyDispatchTransition(OrderItem item, ItemStatus target) {
        if (target == ItemStatus.PREPARING) {
            if (item.getStatus() != ItemStatus.PENDING) {
                throw ApiException.conflict("Transición de estado no permitida: "
                        + item.getStatus().getCode() + " → " + target.getCode());
            }
            deductStockForItem(item);
            supplyReservationRepository.deleteByOrderItemId(item.getId());
            item.setStatus(ItemStatus.PREPARING);
        } else {
            if (item.getStatus() != ItemStatus.PREPARING) {
                throw ApiException.conflict("Transición de estado no permitida: "
                        + item.getStatus().getCode() + " → " + target.getCode());
            }
            item.setStatus(ItemStatus.READY);
        }
        OrderItem saved = orderItemRepository.save(item);
        return OrderItemResponse.from(saved, itemModifierRepository.findByOrderItemId(saved.getId()));
    }

    /**
     * (M4) Ítems {@code PENDING} de la comanda ordenados por {@code id} ASC: la evaluación de
     * la transmisión es determinista (primer fallo ⇒ mensaje determinista, §4.4.1 regla 2).
     * Los ítems {@code READY}/{@code DELIVERED} supervivientes de un reenvío tras reversión no
     * se validan ni se reservan (§11.6).
     */
    private List<OrderItem> pendingItemsSorted(List<OrderItem> items) {
        return items.stream()
                .filter(item -> item.getStatus() == ItemStatus.PENDING)
                .sorted(Comparator.comparing(OrderItem::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /**
     * (M4) Validación de stock de la transmisión {@code OPEN→SENT} (§4.4.1 regla 2 / §6.3):
     * se evalúan TODOS los ítems {@code PENDING} antes de escribir nada; el primer fallo
     * responde 409 «Stock insuficiente para el producto {@code <nombre>}» sin escritura
     * parcial (estado sigue OPEN, {@code sentAt} sigue null, cero filas de reserva).
     * <ul>
     *   <li>Compuesto: disponible vía la sobrecarga de {@code ProductService.isProductAvailable}
     *       con exclusión de las filas propias del ítem (idempotencia de la fórmula, §6.3/§11.19).</li>
     *   <li>Simple: exige {@code product.stockCurrent ≥ item.quantity}, más estricta que la
     *       disponibilidad dinámica {@code > 0} (§11.19: al transmitir se compromete la
     *       cantidad completa del ítem).</li>
     * </ul>
     */
    private void validateStockForTransmission(List<OrderItem> items) {
        for (OrderItem pendingItem : pendingItemsSorted(items)) {
            Product product = pendingItem.getProduct();
            if (product == null) {
                continue;
            }
            if (Boolean.TRUE.equals(product.getIsComposite())) {
                if (!productService.isProductAvailable(product.getId(), pendingItem.getQuantity(), pendingItem.getId())) {
                    throw ApiException.conflict("Stock insuficiente para el producto " + product.getName());
                }
            } else {
                BigDecimal stock = product.getStockCurrent() == null ? BigDecimal.ZERO : product.getStockCurrent();
                if (stock.compareTo(BigDecimal.valueOf(pendingItem.getQuantity())) < 0) {
                    throw ApiException.conflict("Stock insuficiente para el producto " + product.getName());
                }
            }
        }
    }

    /**
     * (M4) Crea (recrea por completo) las reservas de un ítem compuesto (§4.4.1 regla 3 / §2.5):
     * una fila por línea de receta con {@code quantity > 0} y
     * {@code quantity = recipe.quantity × item.quantity}. Las filas previas del ítem se
     * liberan antes de insertar (las reservas se recrean completas por ítem, nunca se insertan
     * filas junto a las existentes sin liberar antes las previas, §9.3 I-03). Los productos
     * simples no generan reservas (se controlan sobre {@code products.stock_current}, §6.3).
     * Escritura del servidor: {@code syncStatus = SYNCED} (§2.1.3).
     */
    private void createReservationsForItem(OrderItem item) {
        Product product = item.getProduct();
        if (product == null || !Boolean.TRUE.equals(product.getIsComposite())) {
            return;
        }
        supplyReservationRepository.deleteByOrderItemId(item.getId());
        for (Recipe recipe : recipeRepository.findByProductId(product.getId())) {
            if (recipe.getQuantity() == null || recipe.getQuantity().signum() <= 0) {
                continue;
            }
            SupplyReservation reservation = new SupplyReservation();
            reservation.setSupply(recipe.getSupply());
            reservation.setOrderItem(item);
            reservation.setQuantity(recipe.getQuantity().multiply(BigDecimal.valueOf(item.getQuantity())));
            reservation.setSyncStatus("SYNCED");
            supplyReservationRepository.save(reservation);
        }
    }

    /**
     * (M4) Recalcula las reservas de un ítem cuyo {@code quantity} cambió (§6.2 / §4.4.5):
     * libera las filas previas y las recrea a {@code recipe.quantity × nuevo quantity}.
     * Si la cantidad subió, re-valida la disponibilidad excluyendo las filas propias del ítem
     * (idempotencia: sus filas van a reemplazarse, no sumarse, §6.3/§11.19) ⇒ 409 «Stock
     * insuficiente para el producto {@code <nombre>}»; si bajó, recalcula sin validación (la
     * demanda nunca sube). Ítems sin filas (comanda OPEN u offline): comportamiento M3 intacto.
     */
    private void recalculateReservationsForQuantity(OrderItem item, Integer newQuantity, boolean quantityIncreased) {
        if (supplyReservationRepository.findByOrderItemId(item.getId()).isEmpty()) {
            return;
        }
        if (quantityIncreased) {
            Product product = item.getProduct();
            if (product != null && Boolean.TRUE.equals(product.getIsComposite())
                    && !productService.isProductAvailable(product.getId(), newQuantity, item.getId())) {
                throw ApiException.conflict("Stock insuficiente para el producto " + product.getName());
            }
        }
        createReservationsForItem(item);
    }

    /**
     * (M4) Deducción definitiva de existencias al pasar el ítem a {@code PREPARING}
     * (RF-28 / CH-M02-09, §6.2): compuesto ⇒ por línea de receta
     * {@code supply.stockCurrent -= recipe.quantity × item.quantity}; simple ⇒
     * {@code product.stockCurrent -= item.quantity}. Deducción incondicional: el guard de
     * transición desde {@code PENDING} la hace idempotente y RN-05 admite saldos negativos
     * transitorios si el stock cayó entre la transmisión y la preparación (§7.4).
     */
    private void deductStockForItem(OrderItem item) {
        Product product = item.getProduct();
        if (product == null) {
            return;
        }
        if (Boolean.TRUE.equals(product.getIsComposite())) {
            for (Recipe recipe : recipeRepository.findByProductId(product.getId())) {
                Supply supply = recipe.getSupply();
                BigDecimal stock = supply.getStockCurrent() == null ? BigDecimal.ZERO : supply.getStockCurrent();
                supply.setStockCurrent(stock.subtract(recipe.getQuantity()
                        .multiply(BigDecimal.valueOf(item.getQuantity()))));
                supplyRepository.save(supply);
            }
        } else {
            BigDecimal stock = product.getStockCurrent() == null ? BigDecimal.ZERO : product.getStockCurrent();
            product.setStockCurrent(stock.subtract(BigDecimal.valueOf(item.getQuantity())));
            productRepository.save(product);
        }
    }

    /**
     * (M4) Materializa la merma en {@code inventory_adjustments} (RF-17 / RF-29, §4.4.4 / §11.8):
     * una fila de auditoría pura por línea de receta del producto compuesto —
     * {@code adjustmentType = "negative"}, motivo {@code "Merma"}, {@code user = authorizedByUser}
     * y {@code quantity = recipe.quantity × cantidadMerma} — SIN descontar stock adicional
     * (los insumos ya fueron deducidos al pasar el ítem a PREPARING; prohibido el doble
     * descuento). Escritura directa con {@link InventoryAdjustmentRepository#save}: nunca vía
     * {@code InventoryAdjustmentService.createInventoryAdjustment}, que además descontaría
     * stock (§11.8 regla b). Solo compuestos: el desperdicio de simples queda evidenciado en
     * {@code isWaste}/{@code wasteQuantity}.
     */
    private void recordWasteAdjustments(OrderItem item, User authorizedByUser, BigDecimal wasteQuantity) {
        Product product = item.getProduct();
        if (product == null || !Boolean.TRUE.equals(product.getIsComposite())
                || authorizedByUser == null || wasteQuantity == null) {
            return;
        }
        for (Recipe recipe : recipeRepository.findByProductId(product.getId())) {
            InventoryAdjustment adjustment = new InventoryAdjustment();
            adjustment.setSupply(recipe.getSupply());
            adjustment.setUser(authorizedByUser);
            adjustment.setAdjustmentType("negative");
            adjustment.setQuantity(recipe.getQuantity().multiply(wasteQuantity));
            adjustment.setReason("Merma");
            adjustment.setSyncStatus("SYNCED");
            inventoryAdjustmentRepository.save(adjustment);
        }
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
