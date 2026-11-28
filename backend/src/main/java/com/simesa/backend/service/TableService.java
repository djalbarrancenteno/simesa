package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.TableRequest;
import com.simesa.backend.dto.TableResponse;
import com.simesa.backend.dto.TableStatusRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.Sector;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.SectorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Gestión de mesas del salón (CH-M03-01, CH-M03-02, RF-11, RF-12).
 * <p>
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §4.3} y §7.1.
 */
@Service
public class TableService {

    private static final List<OrderStatus> ACTIVE_ORDER_STATUSES =
            List.of(OrderStatus.OPEN, OrderStatus.SENT);

    private final DiningTableRepository diningTableRepository;
    private final SectorRepository sectorRepository;
    private final CustomerOrderRepository customerOrderRepository;

    public TableService(DiningTableRepository diningTableRepository,
                        SectorRepository sectorRepository,
                        CustomerOrderRepository customerOrderRepository) {
        this.diningTableRepository = diningTableRepository;
        this.sectorRepository = sectorRepository;
        this.customerOrderRepository = customerOrderRepository;
    }

    /** Lista mesas con filtros opcionales (sectorId, status, isActive) ordenadas por sector y número. */
    @Transactional(readOnly = true)
    public List<TableResponse> listTables(Integer sectorId, TableStatus status, Boolean isActive) {
        List<DiningTable> tables = diningTableRepository.findAll().stream()
                .filter(t -> sectorId == null || (t.getSector() != null && t.getSector().getId().equals(sectorId)))
                .filter(t -> status == null || t.getStatus().equals(status))
                .filter(t -> isActive == null || t.getIsActive().equals(isActive))
                .toList();
        return tables.stream()
                .sorted(Comparator.comparing(
                        (DiningTable t) -> t.getSector() != null && t.getSector().getName() != null
                                ? t.getSector().getName()
                                : ""))
                .sorted(Comparator.comparing(
                        (DiningTable t) -> t.getNumberIdentifier() == null ? "" : t.getNumberIdentifier(),
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(t -> TableResponse.from(t, findActiveOrder(t.getId())))
                .toList();
    }

    /** Obtiene una mesa por id (404 si no existe) con su comanda activa. */
    @Transactional(readOnly = true)
    public TableResponse getTable(Integer id) {
        DiningTable table = diningTableRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Mesa no encontrada"));
        return TableResponse.from(table, findActiveOrder(table.getId()));
    }

    /** Crea una mesa (404 si el sector no existe, 409 si el identificador ya existe). */
    @Transactional
    public TableResponse createTable(TableRequest request) {
        Sector sector = sectorRepository.findById(request.sectorId())
                .orElseThrow(() -> ApiException.notFound("Sector no encontrado"));
        if (diningTableRepository.existsByNumberIdentifier(request.numberIdentifier())) {
            throw ApiException.conflict("Ya existe una mesa con ese identificador");
        }
        DiningTable table = new DiningTable();
        table.setSector(sector);
        table.setNumberIdentifier(request.numberIdentifier());
        table.setCapacity(request.capacity() == null ? 4 : request.capacity());
        table.setStatus(TableStatus.AVAILABLE);
        table.setIsActive(request.isActive() == null ? Boolean.TRUE : request.isActive());
        DiningTable saved = diningTableRepository.save(table);
        return TableResponse.from(saved, null);
    }

    /** Actualiza una mesa (404 si no existe, 409 si el identificador queda duplicado). */
    @Transactional
    public TableResponse updateTable(Integer id, TableRequest request) {
        DiningTable table = diningTableRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Mesa no encontrada"));
        if (diningTableRepository.existsByNumberIdentifier(request.numberIdentifier())
                && !request.numberIdentifier().equals(table.getNumberIdentifier())) {
            throw ApiException.conflict("Ya existe una mesa con ese identificador");
        }
        Sector sector = sectorRepository.findById(request.sectorId())
                .orElseThrow(() -> ApiException.notFound("Sector no encontrado"));
        table.setSector(sector);
        table.setNumberIdentifier(request.numberIdentifier());
        table.setCapacity(request.capacity() == null ? table.getCapacity() : request.capacity());
        table.setStatus(request.status() != null ? request.status() : table.getStatus());
        table.setIsActive(request.isActive() != null ? request.isActive() : table.getIsActive());
        DiningTable saved = diningTableRepository.save(table);
        return TableResponse.from(saved, findActiveOrder(saved.getId()));
    }

    /** Desactiva una mesa (soft delete, 409 si tiene una comanda activa). */
    @Transactional
    public MessageResponse deleteTable(Integer id) {
        DiningTable table = diningTableRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Mesa no encontrada"));
        if (findActiveOrder(id) != null) {
            throw ApiException.conflict("No se puede desactivar la mesa: tiene una comanda activa");
        }
        table.setIsActive(Boolean.FALSE);
        diningTableRepository.save(table);
        return new MessageResponse("Mesa desactivada correctamente");
    }

    /**
     * Cambia el estado operativo de una mesa según la matriz §7.1 (CH-M03-02).
     * <p>
     * Hardening RBAC 27-11-2026 (RF-12): el rol llega desde el controlador
     * ({@code SecurityUtils.getCurrentUserRole()}). {@code admin} y {@code waiter}
     * pueden aplicar todas las transiciones; {@code cashier} solo puede LIBERAR
     * la mesa tras el cobro (OCCUPIED→AVAILABLE, TO_BILL→AVAILABLE); el ciclo
     * AVAILABLE↔RESERVED (gestión de reservas, RF-12) le responde 403.
     */
    @Transactional
    public TableResponse patchStatus(Integer id, TableStatusRequest request, String role) {
        DiningTable table = diningTableRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Mesa no encontrada"));
        TableStatus target = request.status();
        // Guardia RBAC: el cajero no gestiona disponibilidad ni reservas, solo libera.
        if ("cashier".equals(role)
                && !(TableStatus.AVAILABLE.equals(target)
                     && (table.getStatus() == TableStatus.OCCUPIED || table.getStatus() == TableStatus.TO_BILL))) {
            throw ApiException.forbidden(
                    "El cajero solo puede liberar la mesa (transición a AVAILABLE)");
        }
        if (!Boolean.TRUE.equals(table.getIsActive())) {
            throw ApiException.conflict("La mesa está inactiva");
        }
        if (target == TableStatus.AVAILABLE && findActiveOrder(id) != null) {
            throw ApiException.conflict("No se puede cambiar el estado de una mesa con comanda activa a AVAILABLE");
        }
        TableStatus current = table.getStatus();
        if (current.equals(target)) {
            throw ApiException.conflict("La mesa ya se encuentra en estado " + target.getCode());
        }
        TableStatus allowed = allowedTransition(current);
        if (allowed == null || !allowed.equals(target)) {
            throw ApiException.conflict(
                    "Transición de estado no permitida: " + current.getCode() + " → " + target.getCode());
        }
        table.setStatus(target);
        DiningTable saved = diningTableRepository.save(table);
        return TableResponse.from(saved, findActiveOrder(saved.getId()));
    }

    private TableStatus allowedTransition(TableStatus from) {
        return switch (from) {
            case AVAILABLE -> TableStatus.RESERVED;
            case RESERVED -> TableStatus.AVAILABLE;
            case OCCUPIED -> TableStatus.AVAILABLE;
            case TO_BILL -> TableStatus.AVAILABLE;
        };
    }

    private CustomerOrder findActiveOrder(Integer tableId) {
        return customerOrderRepository.findByTableIdAndStatusIn(tableId, ACTIVE_ORDER_STATUSES)
                .stream()
                .findFirst()
                .orElse(null);
    }
}
