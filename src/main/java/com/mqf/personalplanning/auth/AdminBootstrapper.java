package com.mqf.personalplanning.auth;

import com.mqf.personalplanning.common.time.AppClock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "true", matchIfMissing = true)
public class AdminBootstrapper {

    static final String DEFAULT_PASSWORD_PLACEHOLDER = "change-me-in-env";
    static final String MISSING_ADMIN_SECRET_MESSAGE =
            "Admin password must be configured with ADMIN_PASSWORD or ADMIN_PASSWORD_HASH";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String username;
    private final String password;
    private final String passwordHash;

    public AdminBootstrapper(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            Clock clock,
            @Value("${app.admin.username}") String username,
            @Value("${app.admin.password}") String password,
            @Value("${app.admin.password-hash:}") String passwordHash
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.username = username;
        this.password = password;
        this.passwordHash = passwordHash;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void bootstrapAdmin() {
        if (userRepository.findByUsername(username).isPresent()) {
            return;
        }

        validateAdminSecret(password, passwordHash);

        OffsetDateTime now = AppClock.now(clock);
        String storedPasswordHash = StringUtils.hasText(passwordHash)
                ? passwordHash
                : passwordEncoder.encode(password);

        userRepository.insert(new AppUser(
                UUID.randomUUID(),
                username,
                storedPasswordHash,
                UserRole.ADMIN,
                true,
                now,
                now
        ));
    }

    static void validateAdminSecret(String password, String passwordHash) {
        if (StringUtils.hasText(passwordHash)) {
            return;
        }
        if (!StringUtils.hasText(password) || DEFAULT_PASSWORD_PLACEHOLDER.equals(password)) {
            throw new IllegalStateException(MISSING_ADMIN_SECRET_MESSAGE);
        }
    }
}
