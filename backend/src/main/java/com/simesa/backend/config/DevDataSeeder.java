package com.simesa.backend.config;

import com.simesa.backend.model.Role;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.RoleRepository;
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

        System.out.println("DevDataSeeder: usuario admin listo (admin / admin123)");
    }
}
