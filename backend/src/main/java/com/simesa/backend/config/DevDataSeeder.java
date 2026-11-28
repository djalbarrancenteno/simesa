package com.simesa.backend.config;

import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.PreparationArea;
import com.simesa.backend.model.Reservation;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.Sector;
import com.simesa.backend.model.SystemConfig;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.ReservationStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.PreparationAreaRepository;
import com.simesa.backend.repository.ReservationRepository;
import com.simesa.backend.repository.RoleRepository;
import com.simesa.backend.repository.SectorRepository;
import com.simesa.backend.repository.SystemConfigRepository;
import com.simesa.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Configuration
public class DevDataSeeder implements CommandLineRunner {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SectorRepository sectorRepository;

    @Autowired
    private DiningTableRepository diningTableRepository;

    @Autowired
    private PreparationAreaRepository preparationAreaRepository;

    /** (M5 §8.1) Fila única de parámetros globales que la caja consume (RF-30/RF-31). */
    @Autowired
    private SystemConfigRepository systemConfigRepository;

    /** (M7 §6) Reservas formales de ejemplo para el libro de reservas (Fase 7.1). */
    @Autowired
    private ReservationRepository reservationRepository;

    @Override
    public void run(String... args) {
        Role adminRole = roleRepository.findByName("admin")
                .orElseGet(() -> roleRepository.save(
                        new Role("admin", "Administrador: acceso total al sistema.")
                ));

        User adminUser = userRepository.findByUsername("admin").orElseGet(User::new);
        adminUser.setUsername("admin");
        adminUser.setPasswordHash(passwordEncoder.encode("admin123"));
        adminUser.setFullName("Administrador Principal");
        adminUser.setRole(adminRole);
        adminUser.setIsActive(true);
        userRepository.save(adminUser);

        seedSectorsAndTables();
        seedPreparationAreas();

        System.out.println("DevDataSeeder: 3 sectores y 7 mesas de ejemplo listos");
        System.out.println("DevDataSeeder: 2 áreas de preparación de ejemplo listas");

        // (M5 §8.2) Usuario cajero opcional para pruebas manuales de caja (patrón M3 §8.2.6).
        seedCashierUser();

        // (RF-02/RNF-04) Cuentas operativas reales por rol para pruebas manuales
        // (patrón M3 §8.2.6): mesonero y cocina. Idempotentes: no duplican ni resetean.
        seedOperationalUsers();

        // (M5 §8.1) Fila única de system_config (id = 1) con defaults §8.1.
        seedSystemConfig();

        // (M7 §6) Reservas formales de ejemplo (2 ACTIVE futuras + 1 FULFILLED de ayer).
        seedReservations();
    }

    /**
     * (M5 §8.2) Usuario {@code cajero} opcional para pruebas manuales de caja
     * ({@code cajero / cajero123}, rol {@code cashier}, activo): patrón del waiter de
     * M3 §8.2.6. Idempotente: no duplica si ya existe.
     */
    private void seedCashierUser() {
        Role cashierRole = roleRepository.findByName("cashier")
                .orElseGet(() -> roleRepository.save(
                        new Role("cashier", "Cajero: turnos de caja, cobros y facturación de comandas.")
                ));
        if (userRepository.findByUsername("cajero").isEmpty()) {
            User cashier = new User("cajero", passwordEncoder.encode("cajero123"),
                    "Cajero de Pruebas", cashierRole);
            cashier.setIsActive(true);
            userRepository.save(cashier);
        }
    }

    /**
     * (RF-02 / RNF-04) Cuentas operativas reales por rol para probar cada vista del
     * sistema: {@code mesonero / mesonero123} (rol {@code waiter}, prescrito por
     * M3 §8.2.6) y {@code cocina / cocina123} (rol {@code kitchen}). La cuenta
     * {@code cajero / cajero123} la crea {@link #seedCashierUser()}.
     * <p>
     * Idempotentes con el patrón {@code createIfAbsent}: si la cuenta ya existe no se
     * duplica ni se resetea su contraseña (a diferencia del {@code admin}, que sí se
     * re-normaliza en cada arranque). Los roles se crean con las descripciones en
     * español del {@code data.sql} si aún no existen.
     */
    private void seedOperationalUsers() {
        Role waiterRole = roleRepository.findByName("waiter")
                .orElseGet(() -> roleRepository.save(
                        new Role("waiter", "Mesonero: apertura y edición de comandas en salón y atención de mesas.")
                ));
        Role kitchenRole = roleRepository.findByName("kitchen")
                .orElseGet(() -> roleRepository.save(
                        new Role("kitchen", "Cocina/Barra: visualización y preparación de pedidos en pantalla KDS.")
                ));

        if (userRepository.findByUsername("mesonero").isEmpty()) {
            User waiter = new User("mesonero", passwordEncoder.encode("mesonero123"),
                    "Mesonero de Pruebas", waiterRole);
            waiter.setIsActive(true);
            userRepository.save(waiter);
        }
        if (userRepository.findByUsername("cocina").isEmpty()) {
            User kitchen = new User("cocina", passwordEncoder.encode("cocina123"),
                    "Cocina de Pruebas", kitchenRole);
            kitchen.setIsActive(true);
            userRepository.save(kitchen);
        }
    }

    /**
     * (M5 §8.1) Semilla idempotente de la fila única de {@code system_config} (id = 1):
     * identidad del establecimiento, tasa 36.0000 y al�cuotas 16.00/3.00
     * ({@code MODULO5_BACKEND_SPEC.md §8.1}). No se siembran turnos, facturas ni pagos.
     * Reiniciar no duplica ni sobrescribe valores editados por el administrador.
     */
    private void seedSystemConfig() {
        systemConfigRepository.findById(1).orElseGet(() -> {
            SystemConfig config = new SystemConfig();
            config.setCompanyName("Restaurante SIMESA");
            config.setCompanyTaxId("J-00000000-0");
            config.setAddress("Dirección principal del establecimiento");
            config.setPhone("0000-0000000");
            config.setLogoPath(null);
            config.setExchangeRate(new java.math.BigDecimal("36.0000"));
            config.setIvaPercentage(new java.math.BigDecimal("16.00"));
            config.setIgtfPercentage(new java.math.BigDecimal("3.00"));
            config.setSyncStatus("SYNCED");
            // La tabla es nueva: el primer INSERT ocupa el id 1 (IDENTITY), que es lo que
            // los servicios y la precuenta resuelven con findById(1).
            return systemConfigRepository.save(config);
        });
        System.out.println("DevDataSeeder: configuración del sistema lista");
    }

    /**
     * Semilla idempotente de sectores y mesas de ejemplo para el módulo 3 (Fase 3.1, CH-M03-01/02).
     * <p>
     * Datos mínimos exigidos por {@code MODULO3_BACKEND_SPEC.md §8.2}: 3 sectores y 7 mesas.
     * Idempotencia por clave natural: {@code findByName} / {@code findByNumberIdentifier}
     * con {@code orElseGet} sobre la clave natural de cada registro.
     */
    private void seedSectorsAndTables() {
        Sector salonPrincipal = sectorRepository.findByName("Salón Principal")
                .orElseGet(() -> sectorRepository.save(new Sector("Salón Principal")));
        Sector terraza = sectorRepository.findByName("Terraza")
                .orElseGet(() -> sectorRepository.save(new Sector("Terraza")));
        Sector vip = sectorRepository.findByName("VIP")
                .orElseGet(() -> sectorRepository.save(new Sector("VIP")));

        diningTableRepository.findByNumberIdentifier("M-01").orElseGet(() -> saveTable(salonPrincipal, "M-01", 4));
        diningTableRepository.findByNumberIdentifier("M-02").orElseGet(() -> saveTable(salonPrincipal, "M-02", 4));
        diningTableRepository.findByNumberIdentifier("M-03").orElseGet(() -> saveTable(salonPrincipal, "M-03", 2));
        diningTableRepository.findByNumberIdentifier("M-04").orElseGet(() -> saveTable(salonPrincipal, "M-04", 6));
        diningTableRepository.findByNumberIdentifier("T-01").orElseGet(() -> saveTable(terraza, "T-01", 4));
        diningTableRepository.findByNumberIdentifier("T-02").orElseGet(() -> saveTable(terraza, "T-02", 2));
        diningTableRepository.findByNumberIdentifier("V-01").orElseGet(() -> saveTable(vip, "V-01", 8));
    }

    /**
     * Crea una mesa de ejemplo (estado {@code AVAILABLE}, activa) dentro de su sector.
     */
    private DiningTable saveTable(Sector sector, String numberIdentifier, int capacity) {
        DiningTable table = new DiningTable();
        table.setSector(sector);
        table.setNumberIdentifier(numberIdentifier);
        table.setCapacity(capacity);
        table.setStatus(TableStatus.AVAILABLE);
        table.setIsActive(true);
        return diningTableRepository.save(table);
    }

    /**
     * Semilla idempotente de las áreas de preparación de RF-18 (Fase 4.1, CH-M04-01,
     * {@code MODULO4_BACKEND_SPEC.md §8.1}): «Cocina» y «Barra» activas. Los nombres coinciden
     * deliberadamente con los {@code destinationArea} ya usados por productos (default M2) e
     * ítems, de modo que el filtro de la cola KDS resuelve sin migración.
     * Idempotencia por clave natural: {@code findByName(...).orElseGet(save)} — reiniciar no duplica.
     * No se siembran categorías, productos, reservas ni comandas (regla actual).
     */
    private void seedPreparationAreas() {
        preparationAreaRepository.findByName("Cocina")
                .orElseGet(() -> saveArea("Cocina", "Cocina general"));
        preparationAreaRepository.findByName("Barra")
                .orElseGet(() -> saveArea("Barra", "Barra de bebidas"));
    }

    /**
     * Crea un área de preparación de ejemplo (activa) con su descripción.
     */
    private PreparationArea saveArea(String name, String description) {
        PreparationArea area = new PreparationArea();
        area.setName(name);
        area.setDescription(description);
        area.setIsActive(true);
        return preparationAreaRepository.save(area);
    }

    /**
     * Semilla idempotente de reservas formales de ejemplo (Fase 7.1,
     * {@code MODULO7_BACKEND_SPEC.md §6}): 2 reservas {@code ACTIVE} futuras (+2 h y
     * +1 día) sobre mesas existentes y 1 reserva {@code FULFILLED} de ayer. La mesa de
     * una reserva futura queda {@code RESERVED} solo si estaba {@code AVAILABLE} (RN-R2/RN-R3).
     * <p>
     * Idempotencia: las reservas no tienen clave natural única, por lo que la semilla
     * se aplica una sola vez, cuando la tabla {@code reservations} está vacía. Reiniciar
     * nunca duplica filas y respeta los datos creados por los usuarios.
     */
    private void seedReservations() {
        if (reservationRepository.count() > 0) {
            return;
        }
        DiningTable m01 = diningTableRepository.findByNumberIdentifier("M-01").orElse(null);
        DiningTable m02 = diningTableRepository.findByNumberIdentifier("M-02").orElse(null);
        DiningTable m03 = diningTableRepository.findByNumberIdentifier("M-03").orElse(null);

        if (m01 != null) {
            saveReservation(m01, "Reserva Familiar Pérez", "0414-1111111",
                    OffsetDateTime.now(ZoneOffset.UTC).plusHours(2), ReservationStatus.ACTIVE);
        }
        if (m02 != null) {
            saveReservation(m02, "Reserva Aniversario Gómez", "0412-2222222",
                    OffsetDateTime.now(ZoneOffset.UTC).plusDays(1), ReservationStatus.ACTIVE);
        }
        if (m03 != null) {
            saveReservation(m03, "Cliente Cumplida Ayer", "0416-3333333",
                    OffsetDateTime.now(ZoneOffset.UTC).minusDays(1), ReservationStatus.FULFILLED);
        }
        System.out.println("DevDataSeeder: reservas de ejemplo listas");
    }

    /**
     * Crea una reserva de ejemplo y marca {@code RESERVED} la mesa solo si estaba
     * {@code AVAILABLE} (spec §6). Módulo 100 % online: {@code sync_status = SYNCED}.
     */
    private void saveReservation(DiningTable table, String clientName, String clientPhone,
                                 OffsetDateTime reservationTime, ReservationStatus status) {
        Reservation reservation = new Reservation();
        reservation.setTable(table);
        reservation.setClientName(clientName);
        reservation.setClientPhone(clientPhone);
        reservation.setReservationTime(reservationTime);
        reservation.setStatus(status);
        reservation.setSyncStatus("SYNCED");
        reservationRepository.save(reservation);
        if (status == ReservationStatus.ACTIVE && table.getStatus() == TableStatus.AVAILABLE) {
            table.setStatus(TableStatus.RESERVED);
            diningTableRepository.save(table);
        }
    }
}
