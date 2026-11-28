package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.TableRequest;
import com.simesa.backend.dto.TableResponse;
import com.simesa.backend.dto.TableStatusRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.Sector;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.SectorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para TableService (CH-M03-01, CH-M03-02).
 */
@ExtendWith(MockitoExtension.class)
class TableServiceTest {

    @Mock
    private DiningTableRepository diningTableRepository;

    @Mock
    private SectorRepository sectorRepository;

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    @InjectMocks
    private TableService tableService;

    private Sector sector;
    private Sector otroSector;
    private DiningTable table;
    private DiningTable otraTable;

    @BeforeEach
    void setUp() {
        sector = new Sector("Salon Principal");
        sector.setId(1);
        otroSector = new Sector("Terraza");
        otroSector.setId(2);
        table = new DiningTable();
        table.setId(10);
        table.setSector(sector);
        table.setNumberIdentifier("M-01");
        table.setCapacity(4);
        table.setStatus(TableStatus.AVAILABLE);
        table.setIsActive(true);
        otraTable = new DiningTable();
        otraTable.setId(20);
        otraTable.setSector(otroSector);
        otraTable.setNumberIdentifier("M-20");
        otraTable.setCapacity(4);
        otraTable.setStatus(TableStatus.OCCUPIED);
        otraTable.setIsActive(true);
    }

    @Test
    @DisplayName("CH-M03-01: Listar mesas filtrando por sector")
    void testListTablesFilterBySector() {
        when(diningTableRepository.findAll()).thenReturn(List.of(table, otraTable));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());

        List<TableResponse> responses = tableService.listTables(1, null, null);

        assertEquals(1, responses.size());
        assertEquals("M-01", responses.get(0).numberIdentifier());
        assertEquals("Salon Principal", responses.get(0).sectorName());
    }

    @Test
    @DisplayName("CH-M03-01: Listar mesas filtrando por estado y actividad")
    void testListTablesFilterByStatusAndActive() {
        when(diningTableRepository.findAll()).thenReturn(List.of(table, otraTable));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());

        List<TableResponse> responses = tableService.listTables(null, TableStatus.AVAILABLE, Boolean.TRUE);

        assertEquals(1, responses.size());
        assertEquals("M-01", responses.get(0).numberIdentifier());
    }

    @Test
    @DisplayName("CH-M03-01: Obtener mesa por id")
    void testGetTable() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());

        TableResponse response = tableService.getTable(10);

        assertEquals("M-01", response.numberIdentifier());
        assertEquals("Disponible", response.statusLabel());
        assertNull(response.activeOrderId());
    }

    @Test
    @DisplayName("CH-M03-01: Obtener mesa inexistente responde 404")
    void testGetTableNotFound() {
        when(diningTableRepository.findById(99)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> tableService.getTable(99));
        assertTrue(ex.getMessage().contains("Mesa no encontrada"));
    }

    @Test
    @DisplayName("CH-M03-01: Crear mesa aplica defaults (capacity 4, AVAILABLE, activa)")
    void testCreateTableDefaults() {
        when(sectorRepository.findById(1)).thenReturn(Optional.of(sector));
        when(diningTableRepository.existsByNumberIdentifier("M-05")).thenReturn(false);
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        TableResponse response = tableService.createTable(new TableRequest(1, "M-05", null, null, null));

        assertEquals(4, response.capacity());
        assertEquals(TableStatus.AVAILABLE, response.status());
        assertEquals(Boolean.TRUE, response.isActive());
    }

    @Test
    @DisplayName("CH-M03-01: Crear mesa en sector inexistente responde 404")
    void testCreateTableSectorNotFound() {
        when(sectorRepository.findById(1)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.createTable(new TableRequest(1, "M-05", null, null, null)));
        assertTrue(ex.getMessage().contains("Sector no encontrado"));
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("CH-M03-01: Crear mesa con identificador duplicado responde 409")
    void testCreateTableDuplicateIdentifier() {
        when(sectorRepository.findById(1)).thenReturn(Optional.of(sector));
        when(diningTableRepository.existsByNumberIdentifier("M-01")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.createTable(new TableRequest(1, "M-01", null, null, null)));
        assertTrue(ex.getMessage().contains("Ya existe"));
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("CH-M03-01: Actualizar mesa conservando identificador")
    void testUpdateTableSameIdentifier() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(diningTableRepository.existsByNumberIdentifier("M-01")).thenReturn(true);
        when(sectorRepository.findById(1)).thenReturn(Optional.of(sector));
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());

        TableResponse response = tableService.updateTable(10,
                new TableRequest(1, "M-01", 6, TableStatus.RESERVED, true));

        assertEquals(6, response.capacity());
        assertEquals(TableStatus.RESERVED, response.status());
    }

    @Test
    @DisplayName("CH-M03-01: Actualizar mesa con identificador duplicado responde 409")
    void testUpdateTableDuplicateIdentifier() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(diningTableRepository.existsByNumberIdentifier("M-09")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.updateTable(10, new TableRequest(1, "M-09", null, null, null)));
        assertTrue(ex.getMessage().contains("Ya existe"));
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("CH-M03-02: No desactivar mesa con comanda activa")
    void testDeleteTableWithActiveOrder() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(List.of(new CustomerOrder()));

        ApiException ex = assertThrows(ApiException.class, () -> tableService.deleteTable(10));
        assertTrue(ex.getMessage().contains("comanda activa"));
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("CH-M03-02: Desactivar mesa sin comanda activa")
    void testDeleteTable() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        MessageResponse message = tableService.deleteTable(10);

        assertTrue(message.message().contains("desactivada"));
        assertEquals(Boolean.FALSE, table.getIsActive());
    }
    @Test
    @DisplayName("CH-M03-02: Transicion AVAILABLE a RESERVED permitida (admin, RF-12)")
    void testPatchStatusAvailableToReserved() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        TableResponse response = tableService.patchStatus(10, new TableStatusRequest(TableStatus.RESERVED), "admin");

        assertEquals(TableStatus.RESERVED, response.status());
    }

    @Test
    @DisplayName("CH-M03-02: Transicion AVAILABLE a RESERVED permitida (waiter, RF-12)")
    void testPatchStatusAvailableToReservedWaiter() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        TableResponse response = tableService.patchStatus(10, new TableStatusRequest(TableStatus.RESERVED), "waiter");

        assertEquals(TableStatus.RESERVED, response.status());
    }

    @Test
    @DisplayName("CH-M03-02: Transicion al mismo estado responde 409")
    void testPatchStatusSameState() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.patchStatus(10, new TableStatusRequest(TableStatus.AVAILABLE), "admin"));
        assertTrue(ex.getMessage().contains("ya se encuentra"));
    }

    @Test
    @DisplayName("CH-M03-02: Transicion RESERVED a OCCUPIED no permitida")
    void testPatchStatusInvalidTransition() {
        table.setStatus(TableStatus.RESERVED);
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.patchStatus(10, new TableStatusRequest(TableStatus.OCCUPIED), "admin"));
        assertTrue(ex.getMessage().contains("no permitida"));
    }

    @Test
    @DisplayName("CH-M03-02: Cambiar estado de mesa inactiva responde 409")
    void testPatchStatusInactiveTable() {
        table.setIsActive(false);
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.patchStatus(10, new TableStatusRequest(TableStatus.RESERVED), "admin"));
        assertTrue(ex.getMessage().contains("inactiva"));
    }

    @Test
    @DisplayName("CH-M03-02: Mesa en TO_BILL con comanda activa no puede pasar a AVAILABLE")
    void testPatchStatusToBillWithActiveOrder() {
        table.setStatus(TableStatus.TO_BILL);
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(List.of(new CustomerOrder()));

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.patchStatus(10, new TableStatusRequest(TableStatus.AVAILABLE), "admin"));
        assertTrue(ex.getMessage().contains("comanda activa"));
    }

    // --- Hardening RBAC 27-11-2026 (RF-12): cajero = solo liberacion tras el cobro ---

    @Test
    @DisplayName("Hardening RF-12: cashier libera mesa OCCUPIED a AVAILABLE (200)")
    void testPatchStatusCashierOccupiedToAvailable() {
        table.setStatus(TableStatus.OCCUPIED);
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        TableResponse response = tableService.patchStatus(10, new TableStatusRequest(TableStatus.AVAILABLE), "cashier");

        assertEquals(TableStatus.AVAILABLE, response.status());
    }

    @Test
    @DisplayName("Hardening RF-12: cashier libera mesa TO_BILL a AVAILABLE (200)")
    void testPatchStatusCashierToBillToAvailable() {
        table.setStatus(TableStatus.TO_BILL);
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        TableResponse response = tableService.patchStatus(10, new TableStatusRequest(TableStatus.AVAILABLE), "cashier");

        assertEquals(TableStatus.AVAILABLE, response.status());
    }

    @Test
    @DisplayName("Hardening RF-12: cashier no puede reservar (AVAILABLE a RESERVED, 403)")
    void testPatchStatusCashierAvailableToReservedForbidden() {
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.patchStatus(10, new TableStatusRequest(TableStatus.RESERVED), "cashier"));
        assertEquals(403, ex.getStatus().value());
        assertTrue(ex.getMessage().contains("liberar"));
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("Hardening RF-12: cashier no puede cancelar reserva (RESERVED a AVAILABLE, 403)")
    void testPatchStatusCashierReservedToAvailableForbidden() {
        table.setStatus(TableStatus.RESERVED);
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));

        ApiException ex = assertThrows(ApiException.class,
                () -> tableService.patchStatus(10, new TableStatusRequest(TableStatus.AVAILABLE), "cashier"));
        assertEquals(403, ex.getStatus().value());
        assertTrue(ex.getMessage().contains("liberar"));
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("Hardening RF-12: waiter mantiene el ciclo AVAILABLE a RESERVED (regresion)")
    void testPatchStatusWaiterReservedToAvailableRegression() {
        table.setStatus(TableStatus.RESERVED);
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.findByTableIdAndStatusIn(eq(10), anyList()))
                .thenReturn(Collections.emptyList());
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        TableResponse response = tableService.patchStatus(10, new TableStatusRequest(TableStatus.AVAILABLE), "waiter");

        assertEquals(TableStatus.AVAILABLE, response.status());
    }
}
