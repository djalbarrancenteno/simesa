package com.simesa.backend.config;

import com.simesa.backend.model.Role;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.RoleRepository;
import com.simesa.backend.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba de contexto/integración del sembrador {@code DevDataSeeder}
 * (patrón de {@code BackendApplicationTests}, base H2 en memoria aislada:
 * no toca el archivo de desarrollo ~/simeza_h2).
 * <p>
 * RF-02 / RNF-04 / acta de completitud IEEE 830 (27-11-2026): verifica que el
 * seeder deja las cuatro cuentas operativas reales (admin, mesonero, cajero,
 * cocina) con su rol correcto, activas y con contraseña hasheada bcrypt
 * verificable, y que es idempotente (re-ejecutar no duplica).
 */
@SpringBootTest(classes = com.simesa.backend.BackendApplication.class, properties = {
        // Base H2 en memoria aislada para esta prueba.
        "spring.datasource.url=jdbc:h2:mem:seedertest;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        // Semilla SQL compatible H2 (patrón BackendApplicationTests).
        "spring.sql.init.data-locations=optional:classpath:data-test.sql",
        // Sin respaldos programados dentro de la prueba.
        "backup.enabled=false"
})
@Transactional
class DevDataSeederTest {

    @Autowired
    private DevDataSeeder devDataSeeder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    /** El CommandLineRunner no corre en @SpringBootTest: se invoca manualmente, dos veces. */
    private void runSeederTwice() {
        devDataSeeder.run();
        devDataSeeder.run();
    }

    private User requireUser(String username) {
        User user = userRepository.findByUsername(username).orElse(null);
        assertNotNull(user, "Debe existir el usuario seed: " + username);
        return user;
    }

    @Test
    @DisplayName("Seed RF-02: los 4 usuarios operativos existen con su rol correcto y activos")
    void testSeedUsersExistWithRoles() {
        runSeederTwice();

        User admin = requireUser("admin");
        assertEquals("admin", admin.getRole().getName());
        assertTrue(Boolean.TRUE.equals(admin.getIsActive()));

        User mesonero = requireUser("mesonero");
        assertEquals("waiter", mesonero.getRole().getName());
        assertTrue(Boolean.TRUE.equals(mesonero.getIsActive()));

        User cajero = requireUser("cajero");
        assertEquals("cashier", cajero.getRole().getName());
        assertTrue(Boolean.TRUE.equals(cajero.getIsActive()));

        User cocina = requireUser("cocina");
        assertEquals("kitchen", cocina.getRole().getName());
        assertTrue(Boolean.TRUE.equals(cocina.getIsActive()));
    }

    @Test
    @DisplayName("Seed RNF-04: contraseñas hasheadas con bcrypt verificables")
    void testSeedPasswordsAreHashed() {
        runSeederTwice();

        assertTrue(passwordEncoder.matches("admin123", requireUser("admin").getPasswordHash()));
        assertTrue(passwordEncoder.matches("mesonero123", requireUser("mesonero").getPasswordHash()));
        assertTrue(passwordEncoder.matches("cajero123", requireUser("cajero").getPasswordHash()));
        assertTrue(passwordEncoder.matches("cocina123", requireUser("cocina").getPasswordHash()));
    }

    @Test
    @DisplayName("Seed: idempotente — re-ejecutar no duplica usuarios ni roles")
    void testSeedIdempotency() {
        // Invariante absoluta (válida con o sin datos previos en la base de la clase):
        // tras ejecutar el seeder dos veces existen exactamente las 4 cuentas
        // operativas y los 4 roles del sistema, sin duplicados por username o nombre.
        runSeederTwice();

        assertEquals(4L, userRepository.count(),
                "Deben existir exactamente admin, mesonero, cajero y cocina");
        assertEquals(4L, roleRepository.count(),
                "Deben existir exactamente los roles admin, waiter, kitchen y cashier");

        assertEquals(1L, userRepository.findByUsername("admin").stream().count());
        assertEquals(1L, userRepository.findByUsername("mesonero").stream().count());
        assertEquals(1L, userRepository.findByUsername("cajero").stream().count());
        assertEquals(1L, userRepository.findByUsername("cocina").stream().count());
        assertEquals(1L, roleRepository.findByName("waiter").stream().count());
        assertEquals(1L, roleRepository.findByName("kitchen").stream().count());
    }

    @Test
    @DisplayName("Seed: roles waiter y kitchen presentes con descripción en español")
    void testSeedRoleDescriptions() {
        runSeederTwice();

        Role waiter = roleRepository.findByName("waiter").orElse(null);
        assertNotNull(waiter);
        assertNotNull(waiter.getDescription());
        assertTrue(waiter.getDescription().toLowerCase().contains("mesonero"));

        Role kitchen = roleRepository.findByName("kitchen").orElse(null);
        assertNotNull(kitchen);
        assertNotNull(kitchen.getDescription());
        assertTrue(kitchen.getDescription().toLowerCase().contains("cocina"));
    }
}