package com.tomato.auth.service;

import com.tomato.auth.config.AdminBootstrapProperties;
import com.tomato.auth.domain.AccountStatus;
import com.tomato.auth.domain.User;
import com.tomato.auth.domain.UserRole;
import com.tomato.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/**
 * Securely creates an initial ADMIN account solely via environment configuration.
 * Admin accounts can NEVER be created via public registration endpoints.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AdminBootstrapProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapRunner(
            AdminBootstrapProperties properties,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }

        if (isBlank(properties.email()) || isBlank(properties.password())) {
            log.warn("Admin bootstrap enabled but ADMIN_BOOTSTRAP_EMAIL or ADMIN_BOOTSTRAP_PASSWORD is missing; skipping.");
            return;
        }

        String normalizedEmail = properties.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return;
        }

        String phone = isBlank(properties.phoneNumber()) ? null : properties.phoneNumber().trim();
        String fullName = isBlank(properties.fullName()) ? "Tomato Live Admin" : properties.fullName().trim();

        User admin = new User(
                UUID.randomUUID(),
                fullName,
                normalizedEmail,
                phone,
                passwordEncoder.encode(properties.password()),
                UserRole.ADMIN,
                AccountStatus.ACTIVE,
                null
        );
        admin.setEmailVerified(true);
        userRepository.save(admin);
        log.info("Bootstrapped initial ADMIN account id={}", admin.getId());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
