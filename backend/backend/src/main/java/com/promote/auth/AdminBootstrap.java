package com.promote.auth;

import com.promote.domain.User;
import com.promote.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Development-only: creates the FIRST admin. Runs only when PROMOTE_BOOTSTRAP_ENABLED=true and refuses if any admin exists.
 * Credentials come from environment variables (BOOTSTRAP_ADMIN_EMAIL / _NAME / _PASSWORD); nothing is hardcoded.
 */
@Component
@ConditionalOnProperty(name = "promote.bootstrap.enabled", havingValue = "true")
public class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private final UserRepository users;
    private final PasswordEncoder encoder;
    @Value("${BOOTSTRAP_ADMIN_EMAIL:}") private String email;
    @Value("${BOOTSTRAP_ADMIN_NAME:}") private String name;
    @Value("${BOOTSTRAP_ADMIN_PASSWORD:}") private String password;

    public AdminBootstrap(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || name.isBlank() || password.length() < 12) {
            throw new IllegalStateException("Bootstrap needs BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_NAME and a BOOTSTRAP_ADMIN_PASSWORD of at least 12 characters.");
        }
        if (users.existsByRole("admin")) {
            log.warn("An admin already exists; bootstrap skipped.");
            return;
        }
        User u = new User();
        u.setEmail(email.trim().toLowerCase());
        u.setFullName(name);
        u.setRole("admin");
        u.setPasswordHash(encoder.encode(password));
        users.save(u);
        log.info("Admin account created for {}. Unset the BOOTSTRAP_* variables and restart without PROMOTE_BOOTSTRAP_ENABLED.", u.getEmail());
    }
}
