package com.simesa.backend.service;

import com.simesa.backend.dto.ConvertReservationRequest;
import com.simesa.backend.dto.OrderRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.ReservationRequest;
import com.simesa.backend.dto.ReservationResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.Reservation;
import com.simesa.backend.model.enums.ReservationStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reservas formales de mesas: CRUD, vigencia, conversión a comanda y liberación
 * automática por tiempo (Módulo 7, Fase 7.1; RF diferidos de M3 §11.11 — sin RF nuevos).
 * <p>
 * Trazabilidad: {@code MODULO7_BACKEND_SPEC.md §§3-4}.
 * <ul>
 *   <li><b>RN-R1 (vigencia):</b> {@code reservationTime} ≥ hora del servidor (UTC)
 *       en creación; sin pasado en edición.</li>
 *   <li><b>RN-R2 (mesa reservable):</b> mesa activa y no ocupada; {@code AVAILABLE}
 *       pasa a {@code RESERVED} al reservar.</li>
 *   <li><b>RN-R3 (múltiples activas):</b> varias reservas {@code ACTIVE} por mesa;
 *       la mesa solo se libera cuando no queda ninguna.</li>
 *   <li><b>RN-R4 (auto-liberación):</b> evaluación perezosa al inicio de CADA
 *       operación del servicio (sin scheduler, patrón polling LAN): reservas
 *       {@code ACTIVE} con {@code reservationTime < now − gracia} → {@code CANCELLED};
 *       las mesas que quedan sin reservas {@code ACTIVE} y siguen {@code RESERVED}
 *       → {@code AVAILABLE}.</li>
 *   <li><b>RN-R5 (cancelación lógica):</b> {@code DELETE} → {@code CANCELLED}.</li>
 *   <li><b>RN-R6 (conversión):</b> delega en {@link OrderService#openOrder} la
 *       creación de la comanda (idempotencia por {@code clientUuid} y custodia del
 *       M3); reserva → {@code FULFILLED}; mesa → {@code OCCUPIED} por la comanda.</li>
 *   <li><b>RN-R7 (edición restringida):</b> {@code PUT} solo sobre {@code ACTIVE};
 *       re-evalúa mesa de origen y destino.</li>
 * </ul>
 */
@Service
public class ReservationService {

    /**
     * Gracia de la auto-liberación (RN-R4): una reserva vencida se cancela cuando
     * la hora reservada lleva más de 15 minutos en el pasado. Constante documentada
     * del servicio (decisión del supervisor §9.3): sin clave de configuración.
     */
    static final Duration AUTO_RELEASE_GRACE = Duration.ofMinutes(15);

    private final ReservationRepository reservationRepository;
    private final DiningTableRepository diningTableRepository;
    private final OrderService orderService;

    public ReservationService(ReservationRepository reservationRepository,
                              DiningTableRepository diningTableRepository,
                              OrderService orderService) {
        this.reservationRepository = reservationRepository;
        this.diningTableRepository = diningTableRepository;
        this.orderService = orderService;
    }

    /**
     * Lista reservas con filtros combinables (AND) ordenadas ASC por
     * {@code reservationTime}; ejecuta la auto-liberación (RN-R4) antes de consultar.
     * {@code from}/{@code to} son fechas ISO inclusivas en UTC; un rango invertido
     * responde 400 con el literal del patrón M6.
     */
    @Transactional
    public List<ReservationResponse> listReservations(ReservationStatus status, Integer tableId,
                                                      LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("El rango de fechas no es válido");
        }
        autoReleaseExpired();
        List<Reservation> reservations = new ArrayList<>(reservationRepository.findAll());
        reservations.removeIf(reservation -> status != null && reservation.getStatus() != status);
        reservations.removeIf(reservation -> tableId != null
                && (reservation.getTable() == null || !reservation.getTable().getId().equals(tableId)));
        reservations.removeIf(reservation -> from != null
                && reservationTimeUtc(reservation).toLocalDate().isBefore(from));
        reservations.removeIf(reservation -> to != null
                && reservationTimeUtc(reservation).toLocalDate().isAfter(to));
        return reservations.stream()
                .sorted(Comparator.comparing(Reservation::getReservationTime))
                .map(ReservationResponse::from)
                .toList();
    }

    /** Detalle de una reserva (404 si no existe); auto-liberación previa (RN-R4). */
    @Transactional
    public ReservationResponse getReservation(Integer id) {
        autoReleaseExpired();
        return ReservationResponse.from(requireReservation(id));
    }

    /**
     * Crea una reserva (RN-R1, RN-R2, RN-R3): vigencia futura, mesa activa y no
     * ocupada; mesa {@code AVAILABLE} pasa a {@code RESERVED} (una mesa ya
     * {@code RESERVED} se mantiene: RN-R3 permite varias reservas activas).
     */
    @Transactional
    public ReservationResponse createReservation(ReservationRequest request) {
        autoReleaseExpired();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (request.reservationTime().isBefore(now)) {
            throw ApiException.badRequest("La fecha y hora de la reserva debe ser futura");
        }
        DiningTable table = requireReservableTable(request.tableId());
        Reservation reservation = new Reservation();
        reservation.setTable(table);
        reservation.setClientName(request.clientName());
        reservation.setClientPhone(request.clientPhone());
        reservation.setReservationTime(request.reservationTime());
        reservation.setStatus(ReservationStatus.ACTIVE);
        reservation.setSyncStatus("SYNCED");
        Reservation saved = reservationRepository.save(reservation);
        if (table.getStatus() == TableStatus.AVAILABLE) {
            table.setStatus(TableStatus.RESERVED);
            diningTableRepository.save(table);
        }
        return ReservationResponse.from(saved);
    }

    /**
     * Actualiza una reserva (RN-R7, RN-R1, RN-R2, RN-R3): solo {@code ACTIVE};
     * puede cambiar mesa, datos de cliente y hora. Si cambia la mesa, la destino se
     * valida con RN-R2 y la origen se re-evalúa con RN-R3 (liberación si no quedan
     * reservas {@code ACTIVE}). Si la mesa no cambia no se re-evalúa su estado
     * operativo: la reserva editada sigue siendo la reserva {@code ACTIVE} que la
     * sostiene, y la validación RN-R2 de la mesa ocupada ya cubre el alta (el literal
     * de RN-R2 está pensado para el momento de reservar, no para editar la hora).
     */
    @Transactional
    public ReservationResponse updateReservation(Integer id, ReservationRequest request) {
        autoReleaseExpired();
        Reservation reservation = requireReservation(id);
        if (reservation.getStatus() != ReservationStatus.ACTIVE) {
            throw closedReservation();
        }
        if (request.reservationTime().isBefore(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw ApiException.badRequest("La fecha y hora de la reserva debe ser futura");
        }
        DiningTable currentTable = reservation.getTable();
        DiningTable targetTable = requireReservableTable(request.tableId());
        boolean tableChanged = !targetTable.getId().equals(currentTable.getId());

        reservation.setTable(targetTable);
        reservation.setClientName(request.clientName());
        reservation.setClientPhone(request.clientPhone());
        reservation.setReservationTime(request.reservationTime());
        reservation.setSyncStatus("SYNCED");
        Reservation saved = reservationRepository.save(reservation);

        if (tableChanged) {
            // Mesa de origen (RN-R3): se libera solo si no quedó ninguna ACTIVE.
            releaseTableIfIdle(currentTable);
            // Mesa de destino (RN-R2): AVAILABLE pasa a RESERVED; RESERVED se mantiene.
            if (targetTable.getStatus() == TableStatus.AVAILABLE) {
                targetTable.setStatus(TableStatus.RESERVED);
                diningTableRepository.save(targetTable);
            }
        }
        return ReservationResponse.from(saved);
    }

    /**
     * Cancela lógicamente una reserva (RN-R5): {@code DELETE} → {@code CANCELLED};
     * luego aplica RN-R4 a la mesa (liberación si no quedan reservas {@code ACTIVE}).
     */
    @Transactional
    public ReservationResponse cancelReservation(Integer id) {
        autoReleaseExpired();
        Reservation reservation = requireReservation(id);
        if (reservation.getStatus() != ReservationStatus.ACTIVE) {
            throw closedReservation();
        }
        reservation.setStatus(ReservationStatus.CANCELLED);
        reservation.setSyncStatus("SYNCED");
        Reservation saved = reservationRepository.save(reservation);
        releaseTableIfIdle(saved.getTable());
        return ReservationResponse.from(saved);
    }

    /**
     * Convierte una reserva en comanda (RN-R6): delega en {@link OrderService#openOrder}
     * la creación de la comanda del M3 — misma semántica de custodia (el usuario que
     * convierte), idempotencia por {@code clientUuid} y efecto de mesa —; la reserva
     * pasa a {@code FULFILLED}. La mesa debe estar {@code AVAILABLE} o {@code RESERVED}:
     * en este último caso se deja {@code AVAILABLE} para que la apertura M3 la ocupe.
     */
    @Transactional
    public OrderResponse convertReservation(Integer id, ConvertReservationRequest request,
                                            Integer userId, String role) {
        autoReleaseExpired();
        Reservation reservation = requireReservation(id);
        if (reservation.getStatus() != ReservationStatus.ACTIVE) {
            throw closedReservation();
        }
        DiningTable table = reservation.getTable();
        if (table.getStatus() == TableStatus.OCCUPIED || table.getStatus() == TableStatus.TO_BILL) {
            throw ApiException.conflict("La mesa está ocupada: no se puede convertir la reserva");
        }
        // Mesa RESERVED por esta reserva: se libera en la misma transacción para que la
        // apertura M3 (que exige AVAILABLE) la deje OCCUPIED con su semántica intacta.
        if (table.getStatus() == TableStatus.RESERVED) {
            table.setStatus(TableStatus.AVAILABLE);
            diningTableRepository.save(table);
        }
        OrderRequest orderRequest = new OrderRequest(
                request.clientUuid(),
                table.getId(),
                null,
                request.dinersCount(),
                request.clientName() != null ? request.clientName() : reservation.getClientName(),
                request.clientTaxId());
        OrderService.OpenOrderResult result = orderService.openOrder(orderRequest, userId, role);
        reservation.setStatus(ReservationStatus.FULFILLED);
        reservation.setSyncStatus("SYNCED");
        reservationRepository.save(reservation);
        return result.orderResponse();
    }

    // -------------------------------------------------------------------------
    // Auto-liberación perezosa (RN-R4) y ayudantes compartidos
    // -------------------------------------------------------------------------

    /**
     * RN-R4: cancela las reservas {@code ACTIVE} cuya hora reservada lleva más de
     * {@link #AUTO_RELEASE_GRACE} en el pasado y libera las mesas que quedan sin
     * reservas {@code ACTIVE} (solo si siguen {@code RESERVED}). Evaluación perezosa:
     * se invoca al inicio de cada operación pública del servicio, sin scheduler.
     */
    private void autoReleaseExpired() {
        OffsetDateTime cutoff = OffsetDateTime.now(ZoneOffset.UTC).minus(AUTO_RELEASE_GRACE);
        List<Reservation> expired = reservationRepository.findByStatus(ReservationStatus.ACTIVE).stream()
                .filter(reservation -> reservation.getReservationTime().isBefore(cutoff))
                .toList();
        if (expired.isEmpty()) {
            return;
        }
        Set<Integer> affectedTableIds = new HashSet<>();
        for (Reservation reservation : expired) {
            reservation.setStatus(ReservationStatus.CANCELLED);
            reservation.setSyncStatus("SYNCED");
            reservationRepository.save(reservation);
            if (reservation.getTable() != null) {
                affectedTableIds.add(reservation.getTable().getId());
            }
        }
        for (Integer tableId : affectedTableIds) {
            releaseTableIfIdle(diningTableRepository.findById(tableId).orElse(null));
        }
    }

    /**
     * RN-R3/RN-R4: libera la mesa (RESERVED → AVAILABLE) solo si ya no tiene
     * reservas {@code ACTIVE}; cualquier otro estado operativo no se toca.
     */
    private void releaseTableIfIdle(DiningTable table) {
        if (table == null || table.getId() == null) {
            return;
        }
        if (reservationRepository.existsByTableIdAndStatus(table.getId(), ReservationStatus.ACTIVE)) {
            return;
        }
        if (table.getStatus() == TableStatus.RESERVED) {
            table.setStatus(TableStatus.AVAILABLE);
            diningTableRepository.save(table);
        }
    }

    /**
     * RN-R2: mesa existente, activa y no ocupada (OCCUPIED/TO_BILL → 409).
     * Estados AVAILABLE/RESERVED son reservables.
     */
    private DiningTable requireReservableTable(Integer tableId) {
        DiningTable table = diningTableRepository.findById(tableId)
                .orElseThrow(() -> ApiException.notFound("Mesa no encontrada"));
        if (!Boolean.TRUE.equals(table.getIsActive())) {
            throw ApiException.conflict("La mesa está inactiva");
        }
        if (table.getStatus() == TableStatus.OCCUPIED || table.getStatus() == TableStatus.TO_BILL) {
            throw ApiException.conflict("La mesa está ocupada: no se puede reservar");
        }
        return table;
    }

    /** Reserva existente o 404 (literal del contrato §4). */
    private Reservation requireReservation(Integer id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Reserva no encontrada"));
    }

    private ApiException closedReservation() {
        return ApiException.conflict("La reserva ya está cerrada");
    }

    /** Fecha y hora de la reserva normalizada a UTC para el filtrado inclusivo. */
    private OffsetDateTime reservationTimeUtc(Reservation reservation) {
        return reservation.getReservationTime().withOffsetSameInstant(ZoneOffset.UTC);
    }
}
