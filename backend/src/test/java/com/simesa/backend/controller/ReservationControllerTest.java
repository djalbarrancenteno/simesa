package com.simesa.backend.controller;

import com.simesa.backend.dto.ConvertReservationRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.ReservationRequest;
import com.simesa.backend.dto.ReservationResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.ReservationStatus;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.ReservationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para ReservationController (Módulo 7, Fase 7.1), Mockito
 * puro sin MockMvc. La sesión JWT se simula mediante SecurityContextHolder
 * (SecurityUtils resuelve el usuario autenticado). La verificación en runtime
 * de los @PreAuthorize es responsabilidad de @security (doctrina M3 §9.2);
 * aquí se adiciona una comprobación estática de las expresiones RN-R8.
 */
@ExtendWith(MockitoExtension.class)
class ReservationControllerTest {

    private static final String ALL_ROLES =
            "hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')";
    private static final String WRITER_ROLES =
            "hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_cashier')";
    private static final String CONVERT_ROLES =
            "hasAnyAuthority('ROLE_admin','ROLE_waiter')";

    @Mock
    private ReservationService reservationService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ReservationController reservationController;

    private User user;
    private ReservationResponse reservationResponse;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(5);
        reservationResponse = new ReservationResponse(1, 11, "M-02", "Cliente Reserva",
                "0414-1111111", OffsetDateTime.now(OffsetDateTime.now().getOffset()).plusHours(2),
                ReservationStatus.ACTIVE, "Activa", null, null);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("mesonero1", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_waiter"))));
        when(userRepository.findByUsername("mesonero1")).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("M7 §4: listar reservas delega en el servicio con filtros")
    void testListReservations() {
        when(reservationService.listReservations(ReservationStatus.ACTIVE, 11, null, null))
                .thenReturn(List.of(reservationResponse));

        List<ReservationResponse> result =
                reservationController.listReservations(ReservationStatus.ACTIVE, 11, null, null);

        assertEquals(1, result.size());
        assertEquals("M-02", result.get(0).tableNumberIdentifier());
        verify(reservationService).listReservations(ReservationStatus.ACTIVE, 11, null, null);
    }

    @Test
    @DisplayName("M7 §4: detalle de reserva delega en el servicio")
    void testGetReservation() {
        when(reservationService.getReservation(1)).thenReturn(reservationResponse);

        ReservationResponse result = reservationController.getReservation(1);

        assertEquals("Cliente Reserva", result.clientName());
        verify(reservationService).getReservation(1);
    }

    @Test
    @DisplayName("M7 §4: crear reserva responde 201")
    void testCreateReservation() {
        ReservationRequest request = new ReservationRequest(10, "Cliente Reserva", "0414-1111111",
                OffsetDateTime.now().plusHours(2));
        when(reservationService.createReservation(request)).thenReturn(reservationResponse);

        ResponseEntity<ReservationResponse> entity = reservationController.createReservation(request);

        assertEquals(201, entity.getStatusCode().value());
        assertNotNull(entity.getBody());
        verify(reservationService).createReservation(request);
    }

    @Test
    @DisplayName("M7 §4: actualizar reserva delega en el servicio")
    void testUpdateReservation() {
        ReservationRequest request = new ReservationRequest(10, "Cliente Editado", null,
                OffsetDateTime.now().plusHours(3));
        when(reservationService.updateReservation(1, request)).thenReturn(reservationResponse);

        ReservationResponse result = reservationController.updateReservation(1, request);

        assertEquals(1, result.id());
        verify(reservationService).updateReservation(1, request);
    }

    @Test
    @DisplayName("M7 §4: cancelación lógica responde 200 con la reserva cancelada")
    void testCancelReservation() {
        ReservationResponse cancelled = new ReservationResponse(1, 11, "M-02", "Cliente Reserva",
                null, reservationResponse.reservationTime(),
                ReservationStatus.CANCELLED, "Cancelada", null, null);
        when(reservationService.cancelReservation(1)).thenReturn(cancelled);

        // El DELETE responde 200 con la reserva cancelada como cuerpo directo.
        ReservationResponse result = reservationController.cancelReservation(1);

        assertEquals(ReservationStatus.CANCELLED, result.status());
        assertEquals("Cancelada", result.statusLabel());
    }

    @Test
    @DisplayName("M7 §4: conversión responde 201 con la comanda creada (M3)")
    void testConvertReservation() {
        authenticate();
        ConvertReservationRequest request =
                new ConvertReservationRequest(UUID.randomUUID(), 4, null, null);
        OrderResponse orderResponse = new OrderResponse(100, request.clientUuid(), 11, "M-02", 5,
                "Mesonero Uno", 4, "Cliente Reserva", null, OrderStatus.OPEN, "Abierta",
                List.of(), BigDecimal.ZERO, 0, "SYNCED", null, null);
        when(reservationService.convertReservation(1, request, 5, "waiter")).thenReturn(orderResponse);

        ResponseEntity<OrderResponse> entity = reservationController.convertReservation(1, request);

        assertEquals(201, entity.getStatusCode().value());
        assertEquals(100, entity.getBody().id());
        verify(reservationService).convertReservation(1, request, 5, "waiter");
    }

    @Test
    @DisplayName("M7 §4: sin sesión la conversión responde 401 y no consulta el servicio")
    void testConvertWithoutSession() {
        ConvertReservationRequest request =
                new ConvertReservationRequest(UUID.randomUUID(), 4, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> reservationController.convertReservation(1, request));

        assertEquals("Sesión inválida", ex.getMessage());
        verifyNoInteractions(reservationService);
    }

    @Test
    @DisplayName("M7 §4: detalle de reserva inexistente propaga 404")
    void testGetReservationNotFound() {
        when(reservationService.getReservation(99)).thenThrow(ApiException.notFound("Reserva no encontrada"));

        ApiException ex = assertThrows(ApiException.class, () -> reservationController.getReservation(99));

        assertEquals("Reserva no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("M7 RN-R8: expresiones @PreAuthorize por endpoint (RN-R8)")
    void testPreAuthorizeExpressions() throws Exception {
        Method list = ReservationController.class.getMethod("listReservations",
                ReservationStatus.class, Integer.class, LocalDate.class, LocalDate.class);
        assertEquals(ALL_ROLES, list.getAnnotation(PreAuthorize.class).value());

        Method get = ReservationController.class.getMethod("getReservation", Integer.class);
        assertEquals(ALL_ROLES, get.getAnnotation(PreAuthorize.class).value());

        Method create = ReservationController.class.getMethod("createReservation", ReservationRequest.class);
        assertEquals(WRITER_ROLES, create.getAnnotation(PreAuthorize.class).value());

        Method update = ReservationController.class.getMethod("updateReservation",
                Integer.class, ReservationRequest.class);
        assertEquals(WRITER_ROLES, update.getAnnotation(PreAuthorize.class).value());

        Method cancel = ReservationController.class.getMethod("cancelReservation", Integer.class);
        assertEquals(WRITER_ROLES, cancel.getAnnotation(PreAuthorize.class).value());

        Method convert = ReservationController.class.getMethod("convertReservation",
                Integer.class, ConvertReservationRequest.class);
        assertEquals(CONVERT_ROLES, convert.getAnnotation(PreAuthorize.class).value());
    }
}
