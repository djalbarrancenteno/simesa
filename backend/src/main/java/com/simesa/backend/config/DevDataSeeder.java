package com.simesa.backend.config;

import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.PreparationArea;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.Sector;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.PreparationAreaRepository;
import com.simesa.backend.repository.RoleRepository;
import com.simesa.backend.repository.SectorRepository;
import com.simesa.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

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
}
