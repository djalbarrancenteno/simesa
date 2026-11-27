package com.simesa.backend.service;

import com.simesa.backend.dto.ConvertReservationRequest;
import com.simesa.backend.dto.OrderRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.ReservationRequest;
import com.simesa.backend.dto.ReservationResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.Reservation;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.ReservationStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para ReservationService (Módulo 7, Fase 7.1,
 * {@code MODULO7_BACKEND_SPEC.md §7}): RN-R1..RN-R7 con Mockito puro y
 * instantes relativos al arranque de cada prueba (deterministas para la
 * gracia de 15 minutos).
 */
@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private DiningTableRepository diningTableRepository;

    @Mock
    private OrderService orderService;

    @InjectMocks
    private ReservationService reservationService;

    private DiningTable availableTable;
    private DiningTable reservedTable;
    private DiningTable occupiedTable;
    private Reservation activeReservation;
    private UUID clientUuid;

    @BeforeEach
    void setUp() {
        availableTable = table(10, "M-01", TableStatus.AVAILABLE);
        reservedTable = table(11, "M-02", TableStatus.RESERVED);
        occupiedTable = table(12, "M-03", TableStatus.OCCUPIED);
        clientUuid = UUID.randomUUID();
        activeReservation = reservation(1, reservedTable, "Cliente Reserva",
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(2), ReservationStatus.ACTIVE);
    }

    private static DiningTable table(int id, String numberIdentifier, TableStatus status) {
        DiningTable table = new DiningTable();
        table.setId(id);
        table.setNumberIdentifier(numberIdentifier);
        table.setStatus(status);
        table.setIsActive(true);
        return table;
    }

    private static Reservation reservation(int id, DiningTable table, String clientName,
                                           OffsetDateTime reservationTime, ReservationStatus status) {
        Reservation reservation = new Reservation();
        reservation.setId(id);
        reservation.setTable(table);
        reservation.setClientName(clientName);
        reservation.setClientPhone("0414-1111111");
        reservation.setReservationTime(reservationTime);
        reservation.setStatus(status);
        reservation.setSyncStatus("SYNCED");
        return reservation;
    }

    private static ReservationRequest request(Integer tableId, OffsetDateTime reservationTime) {
        return new ReservationRequest(tableId, "Cliente Reserva", "0414-1111111", reservationTime);
    }

    private void stubNoExpiredReservations() {
        when(reservationRepository.findByStatus(ReservationStatus.ACTIVE)).thenReturn(List.of());
    }

    // ------------------------------------------------------------------
    // RN-R1: vigencia
    // ------------------------------------------------------------------

    @Test
    @DisplayName("M7 RN-R1: crear reserva con hora en el pasado responde 400")
    void testCreateReservationPastTime() {
        stubNoExpiredReservations();
        OffsetDateTime past = OffsetDateTime.now(ZoneOffset.UTC).minusHours(1);

        ApiException ex = assertThrows(ApiException.class,
                () -> reservationService.createReservation(request(10, past)));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("La fecha y hora de la reserva debe ser futura", ex.getMessage());
        verify(reservationRepository, never()).save(any(Reservation.class));
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("M7 RN-R1: editar reserva con hora en el pasado responde 400")
    void testUpdateReservationPastTime() {
        stubNoExpiredReservations();
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));
        OffsetDateTime past = OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(30);

        ApiException ex = assertThrows(ApiException.class,
                () -> reservationService.updateReservation(1, request(11, past)));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("La fecha y hora de la reserva debe ser futura", ex.getMessage());
    }

    // ------------------------------------------------------------------
    // RN-R2: mesa reservable
    // ------------------------------------------------------------------

    @Test
    @DisplayName("M7 RN-R2: crear sobre mesa AVAILABLE pasa la mesa a RESERVED")
    void testCreateReservationMarksTableReserved() {
        stubNoExpiredReservations();
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(availableTable));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
            Reservation saved = inv.getArgument(0);
            saved.setId(50);
            return saved;
        });
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        ReservationResponse response = reservationService.createReservation(
                request(10, OffsetDateTime.now(ZoneOffset.UTC).plusHours(2)));

        assertEquals(ReservationStatus.ACTIVE, response.status());
        assertEquals("Activa", response.statusLabel());
        assertEquals(10, response.tableId());
        assertEquals("M-01", response.tableNumberIdentifier());
        assertEquals(TableStatus.RESERVED, availableTable.getStatus());
        verify(diningTableRepository).save(availableTable);
    }

    @Test
    @DisplayName("M7 RN-R2: mesa OCCUPIED o TO_BILL responde 409")
    void testCreateReservationOnOccupiedTable() {
        stubNoExpiredReservations();
        DiningTable toBillTable = table(13, "M-04", TableStatus.TO_BILL);
        when(diningTableRepository.findById(12)).thenReturn(Optional.of(occupiedTable));
        when(diningTableRepository.findById(13)).thenReturn(Optional.of(toBillTable));

        for (Integer tableId : new Integer[]{12, 13}) {
            ApiException ex = assertThrows(ApiException.class,
                    () -> reservationService.createReservation(request(tableId,
                            OffsetDateTime.now(ZoneOffset.UTC).plusHours(2))));
            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("La mesa está ocupada: no se puede reservar", ex.getMessage());
        }
        verify(reservationRepository, never()).save(any(Reservation.class));
    }

    @Test
    @DisplayName("M7 RN-R2: mesa inactiva responde 409")
    void testCreateReservationOnInactiveTable() {
        stubNoExpiredReservations();
        DiningTable inactive = table(14, "M-05", TableStatus.AVAILABLE);
        inactive.setIsActive(false);
        when(diningTableRepository.findById(14)).thenReturn(Optional.of(inactive));

        ApiException ex = assertThrows(ApiException.class,
                () -> reservationService.createReservation(request(14,
                        OffsetDateTime.now(ZoneOffset.UTC).plusHours(2))));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("La mesa está inactiva", ex.getMessage());
    }

    // ------------------------------------------------------------------
    // RN-R3: múltiples reservas activas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("M7 RN-R3: se admiten varias reservas ACTIVE y la mesa se mantiene RESERVED")
    void testMultipleActiveReservationsPerTable() {
        stubNoExpiredReservations();
        when(diningTableRepository.findById(11)).thenReturn(Optional.of(reservedTable));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        reservationService.createReservation(request(11, now.plusHours(2)));
        reservationService.createReservation(request(11, now.plusDays(1)));

        assertEquals(TableStatus.RESERVED, reservedTable.getStatus());
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("M7 RN-R3: cancelar una reserva no libera la mesa si quedan otras ACTIVE")
    void testCancelKeepsTableWhenOtherActiveReservationsRemain() {
        stubNoExpiredReservations();
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reservationRepository.existsByTableIdAndStatus(11, ReservationStatus.ACTIVE)).thenReturn(true);

        ReservationResponse response = reservationService.cancelReservation(1);

        assertEquals(ReservationStatus.CANCELLED, response.status());
        assertEquals(TableStatus.RESERVED, reservedTable.getStatus());
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    // ------------------------------------------------------------------
    // RN-R4: auto-liberación perezosa por gracia de 15 minutos
    // ------------------------------------------------------------------

    @Test
    @DisplayName("M7 RN-R4: reserva vencida (+20 min) se cancela y libera la mesa RESERVED")
    void testAutoReleaseExpiredReservation() {
        Reservation expired = reservation(2, reservedTable, "Vencida",
                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(20), ReservationStatus.ACTIVE);
        when(reservationRepository.findByStatus(ReservationStatus.ACTIVE)).thenReturn(List.of(expired));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(diningTableRepository.findById(11)).thenReturn(Optional.of(reservedTable));
        when(reservationRepository.existsByTableIdAndStatus(11, ReservationStatus.ACTIVE)).thenReturn(false);

        List<ReservationResponse> result = reservationService.listReservations(null, null, null, null);

        assertTrue(result.isEmpty());
        assertEquals(ReservationStatus.CANCELLED, expired.getStatus());
        assertEquals(TableStatus.AVAILABLE, reservedTable.getStatus());
        verify(reservationRepository).save(expired);
        verify(diningTableRepository).save(reservedTable);
    }

    @Test
    @DisplayName("M7 RN-R4: reserva dentro de la gracia (5 min) NO se cancela")
    void testAutoReleaseWithinGraceDoesNotCancel() {
        Reservation withinGrace = reservation(3, reservedTable, "En gracia",
                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5), ReservationStatus.ACTIVE);
        when(reservationRepository.findByStatus(ReservationStatus.ACTIVE)).thenReturn(List.of(withinGrace));
        when(reservationRepository.findAll()).thenReturn(List.of(withinGrace));

        List<ReservationResponse> result = reservationService.listReservations(null, null, null, null);

        assertEquals(1, result.size());
        assertEquals(ReservationStatus.ACTIVE, result.get(0).status());
        verify(reservationRepository, never()).save(any(Reservation.class));
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    // ------------------------------------------------------------------
    // RN-R5: cancelación lógica
    // ------------------------------------------------------------------

    @Test
    @DisplayName("M7 RN-R5: cancelar reserva ACTIVE libera la mesa RESERVED sin más ACTIVE")
    void testCancelReleasesIdleTable() {
        stubNoExpiredReservations();
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reservationRepository.existsByTableIdAndStatus(11, ReservationStatus.ACTIVE)).thenReturn(false);

        ReservationResponse response = reservationService.cancelReservation(1);

        assertEquals(ReservationStatus.CANCELLED, response.status());
        assertEquals("Cancelada", response.statusLabel());
        assertEquals(TableStatus.AVAILABLE, reservedTable.getStatus());
        verify(diningTableRepository).save(reservedTable);
    }

    @Test
    @DisplayName("M7 RN-R5: cancelar reserva cerrada (FULFILLED/CANCELLED) responde 409")
    void testCancelClosedReservation() {
        stubNoExpiredReservations();
        Reservation fulfilled = reservation(4, reservedTable, "Cumplida",
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(1), ReservationStatus.FULFILLED);
        Reservation cancelled = reservation(5, reservedTable, "Cancelada",
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(1), ReservationStatus.CANCELLED);
        when(reservationRepository.findById(4)).thenReturn(Optional.of(fulfilled));
        when(reservationRepository.findById(5)).thenReturn(Optional.of(cancelled));

        for (Integer id : new Integer[]{4, 5}) {
            ApiException ex = assertThrows(ApiException.class, () -> reservationService.cancelReservation(id));
            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("La reserva ya está cerrada", ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // RN-R6: conversión a comanda (delega en el flujo M3)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("M7 RN-R6: conversión feliz delega en M3, reserva FULFILLED y mesa OCCUPIED")
    void testConvertHappyPath() {
        stubNoExpiredReservations();
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));
        // El flujo real de M3 (openOrder) deja la mesa OCCUPIED al crear la comanda.
        when(orderService.openOrder(any(OrderRequest.class), eq(7), eq("waiter"))).thenAnswer(inv -> {
            OrderRequest orderRequest = inv.getArgument(0);
            reservedTable.setStatus(TableStatus.OCCUPIED);
            return new OrderService.OpenOrderResult(sampleOrderResponse(orderRequest), true);
        });
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        ConvertReservationRequest convertRequest =
                new ConvertReservationRequest(clientUuid, 4, null, "J-12345678");
        OrderResponse response = reservationService.convertReservation(1, convertRequest, 7, "waiter");

        ArgumentCaptor<OrderRequest> orderCaptor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orderService).openOrder(orderCaptor.capture(), eq(7), eq("waiter"));
        // Custodia = usuario que convierte (7), clientUuid idempotente, clientName por
        // defecto = client_name de la reserva, comensales del request.
        assertEquals(new OrderRequest(clientUuid, 11, null, 4, "Cliente Reserva", "J-12345678"),
                orderCaptor.getValue());
        assertEquals(100, response.id());
        assertEquals(ReservationStatus.FULFILLED, activeReservation.getStatus());
        assertEquals("SYNCED", activeReservation.getSyncStatus());
        assertEquals(TableStatus.OCCUPIED, reservedTable.getStatus());
    }

    @Test
    @DisplayName("M7 RN-R6: conversión con nombre de cliente explícito prevalece")
    void testConvertUsesRequestClientName() {
        stubNoExpiredReservations();
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));
        when(orderService.openOrder(any(OrderRequest.class), eq(7), eq("admin"))).thenAnswer(inv -> {
            OrderRequest orderRequest = inv.getArgument(0);
            reservedTable.setStatus(TableStatus.OCCUPIED);
            return new OrderService.OpenOrderResult(sampleOrderResponse(orderRequest), true);
        });
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        ConvertReservationRequest convertRequest =
                new ConvertReservationRequest(clientUuid, 2, "Cliente Explícito", null);
        reservationService.convertReservation(1, convertRequest, 7, "admin");

        ArgumentCaptor<OrderRequest> orderCaptor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orderService).openOrder(orderCaptor.capture(), eq(7), eq("admin"));
        assertEquals("Cliente Explícito", orderCaptor.getValue().clientName());
    }

    @Test
    @DisplayName("M7 RN-R6: convertir reserva cerrada responde 409 sin crear comanda")
    void testConvertClosedReservation() {
        stubNoExpiredReservations();
        activeReservation.setStatus(ReservationStatus.FULFILLED);
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));

        ApiException ex = assertThrows(ApiException.class, () -> reservationService.convertReservation(
                1, new ConvertReservationRequest(clientUuid, 4, null, null), 7, "waiter"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("La reserva ya está cerrada", ex.getMessage());
        verify(orderService, never()).openOrder(any(OrderRequest.class), any(), any());
    }

    @Test
    @DisplayName("M7 RN-R6: convertir con mesa OCCUPIED o TO_BILL responde 409")
    void testConvertWithOccupiedTable() {
        stubNoExpiredReservations();
        Reservation onOccupied = reservation(6, occupiedTable, "Ocupada",
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(1), ReservationStatus.ACTIVE);
        DiningTable toBillTable = table(13, "M-04", TableStatus.TO_BILL);
        Reservation onToBill = reservation(7, toBillTable, "PorCobrar",
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(1), ReservationStatus.ACTIVE);
        when(reservationRepository.findById(6)).thenReturn(Optional.of(onOccupied));
        when(reservationRepository.findById(7)).thenReturn(Optional.of(onToBill));

        for (Integer id : new Integer[]{6, 7}) {
            ApiException ex = assertThrows(ApiException.class, () -> reservationService.convertReservation(
                    id, new ConvertReservationRequest(clientUuid, 4, null, null), 7, "waiter"));
            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("La mesa está ocupada: no se puede convertir la reserva", ex.getMessage());
        }
        verify(orderService, never()).openOrder(any(OrderRequest.class), any(), any());
    }

    // ------------------------------------------------------------------
    // RN-R7: edición restringida
    // ------------------------------------------------------------------

    @Test
    @DisplayName("M7 RN-R7: editar datos y hora mantiene la mesa intacta")
    void testUpdateReservationSameTable() {
        stubNoExpiredReservations();
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));
        when(diningTableRepository.findById(11)).thenReturn(Optional.of(reservedTable));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        OffsetDateTime newTime = OffsetDateTime.now(ZoneOffset.UTC).plusHours(3);
        ReservationResponse response = reservationService.updateReservation(1,
                new ReservationRequest(11, "Nombre Editado", "0424-2222222", newTime));

        assertEquals("Nombre Editado", response.clientName());
        assertEquals("0424-2222222", response.clientPhone());
        assertEquals(newTime, response.reservationTime());
        assertEquals(TableStatus.RESERVED, reservedTable.getStatus());
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("M7 RN-R7: editar cambiando de mesa libera el origen y reserva el destino")
    void testUpdateReservationMovesTable() {
        stubNoExpiredReservations();
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(availableTable));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reservationRepository.existsByTableIdAndStatus(11, ReservationStatus.ACTIVE)).thenReturn(false);

        ReservationResponse response = reservationService.updateReservation(1, request(10,
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(4)));

        assertEquals(10, response.tableId());
        assertEquals(TableStatus.AVAILABLE, reservedTable.getStatus());
        assertEquals(TableStatus.RESERVED, availableTable.getStatus());
        verify(diningTableRepository).save(reservedTable);
        verify(diningTableRepository).save(availableTable);
    }

    @Test
    @DisplayName("M7 RN-R7: editar reserva cerrada responde 409")
    void testUpdateClosedReservation() {
        stubNoExpiredReservations();
        activeReservation.setStatus(ReservationStatus.CANCELLED);
        when(reservationRepository.findById(1)).thenReturn(Optional.of(activeReservation));

        ApiException ex = assertThrows(ApiException.class, () -> reservationService.updateReservation(1,
                request(11, OffsetDateTime.now(ZoneOffset.UTC).plusHours(2))));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("La reserva ya está cerrada", ex.getMessage());
    }

    // ------------------------------------------------------------------
    // Consultas: detalle 404, listado ASC y filtros (§4)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("M7 §4: detalle de reserva inexistente responde 404")
    void testGetReservationNotFound() {
        stubNoExpiredReservations();
        when(reservationRepository.findById(99)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> reservationService.getReservation(99));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Reserva no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("M7 §4: listado ordenado ASC por reservationTime con filtros AND")
    void testListReservationsSortedAndFiltered() {
        stubNoExpiredReservations();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Reservation far = reservation(1, reservedTable, "Lejana", now.plusDays(2), ReservationStatus.ACTIVE);
        Reservation near = reservation(2, availableTable, "Cercana", now.plusHours(1), ReservationStatus.ACTIVE);
        Reservation cancelled = reservation(3, reservedTable, "Anulada", now.plusDays(1), ReservationStatus.CANCELLED);
        when(reservationRepository.findAll()).thenReturn(List.of(far, near, cancelled));

        // Sin filtros: orden ASC por reservationTime.
        List<ReservationResponse> all = reservationService.listReservations(null, null, null, null);
        assertEquals(List.of(2, 3, 1), all.stream().map(ReservationResponse::id).toList());

        // Filtro status + tableId combinados (AND).
        List<ReservationResponse> byTable = reservationService.listReservations(
                ReservationStatus.ACTIVE, 11, null, null);
        assertEquals(List.of(1), byTable.stream().map(ReservationResponse::id).toList());
    }

    @Test
    @DisplayName("M7 §4: rango de fechas inclusivo por día (UTC)")
    void testListReservationsInclusiveDateRange() {
        stubNoExpiredReservations();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Reservation sameDay = reservation(1, reservedTable, "Mismo Día",
                now.plusDays(2), ReservationStatus.ACTIVE);
        Reservation otherDay = reservation(2, availableTable, "Otro Día",
                now.plusHours(1), ReservationStatus.ACTIVE);
        when(reservationRepository.findAll()).thenReturn(List.of(sameDay, otherDay));

        LocalDate day = now.plusDays(2).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate();
        List<ReservationResponse> result = reservationService.listReservations(null, null, day, day);

        assertEquals(List.of(1), result.stream().map(ReservationResponse::id).toList());
    }

    @Test
    @DisplayName("M7 §4: rango de fechas invertido responde 400 (patrón M6)")
    void testListReservationsInvalidRange() {
        ApiException ex = assertThrows(ApiException.class, () -> reservationService.listReservations(
                null, null, LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 27)));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El rango de fechas no es válido", ex.getMessage());
    }

    // ------------------------------------------------------------------
    // Ayudantes de las pruebas
    // ------------------------------------------------------------------

    private static OrderResponse sampleOrderResponse(OrderRequest orderRequest) {
        return new OrderResponse(100, orderRequest.clientUuid(), 11, "M-02", 7, "Mesonero Uno",
                orderRequest.dinersCount(), orderRequest.clientName(), orderRequest.clientTaxId(),
                OrderStatus.OPEN, "Abierta", List.of(), BigDecimal.ZERO, 0, "SYNCED", null, null);
    }
}
