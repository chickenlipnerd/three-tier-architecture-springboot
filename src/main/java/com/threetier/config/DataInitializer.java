package com.threetier.config;

import com.threetier.model.Role;
import com.threetier.model.User;
import com.threetier.repository.RoleRepository;
import com.threetier.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Set;

/**
 * Runs once on startup. Creates roles and seed users if they don't already exist.
 * Safe to run repeatedly — all inserts are guarded by existence checks.
 *
 * Default credentials (change in production!):
 *   admin@threetier.com / Admin@1234
 *   alice@threetier.com / Password@1
 *   bob@threetier.com   / Password@1
 */
@Configuration
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    CommandLineRunner seedDatabase(RoleRepository roleRepository,
                                   UserRepository userRepository,
                                   PasswordEncoder passwordEncoder) {
        return args -> {

            // ── Roles ──────────────────────────────────────────────────────────
            Role roleUser = roleRepository.findByName(Role.RoleName.ROLE_USER)
                    .orElseGet(() -> {
                        log.info("Creating role: ROLE_USER");
                        return roleRepository.save(new Role(Role.RoleName.ROLE_USER));
                    });

            Role roleAdmin = roleRepository.findByName(Role.RoleName.ROLE_ADMIN)
                    .orElseGet(() -> {
                        log.info("Creating role: ROLE_ADMIN");
                        return roleRepository.save(new Role(Role.RoleName.ROLE_ADMIN));
                    });

            // ── Admin user ─────────────────────────────────────────────────────
            if (!userRepository.existsByEmail("admin@threetier.com")) {
                User admin = new User();
                admin.setName("Admin");
                admin.setEmail("admin@threetier.com");
                admin.setPassword(passwordEncoder.encode("Admin@1234"));
                admin.setRoles(Set.of(roleAdmin, roleUser));
                userRepository.save(admin);
                log.info("Seeded admin user: admin@threetier.com / Admin@1234");
            }

            // ── Regular users ──────────────────────────────────────────────────
            if (!userRepository.existsByEmail("alice@threetier.com")) {
                User alice = new User();
                alice.setName("Alice");
                alice.setEmail("alice@threetier.com");
                alice.setPassword(passwordEncoder.encode("Password@1"));
                alice.setRoles(Set.of(roleUser));
                userRepository.save(alice);
                log.info("Seeded user: alice@threetier.com / Password@1");
            }

            if (!userRepository.existsByEmail("bob@threetier.com")) {
                User bob = new User();
                bob.setName("Bob");
                bob.setEmail("bob@threetier.com");
                bob.setPassword(passwordEncoder.encode("Password@1"));
                bob.setRoles(Set.of(roleUser));
                userRepository.save(bob);
                log.info("Seeded user: bob@threetier.com / Password@1");
            }

            log.info("Database seeding complete. Users: {}, Roles: {}",
                    userRepository.count(), roleRepository.count());
        };
    }
}
