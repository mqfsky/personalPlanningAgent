package com.mqf.personalplanning.auth;

import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AdminBootstrapperTest extends PostgresIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void createsConfiguredAdminUserWhenMissing() {
        AppUser admin = userRepository.findByUsername("admin").orElseThrow();

        assertThat(admin.username()).isEqualTo("admin");
        assertThat(admin.role()).isEqualTo(UserRole.ADMIN);
        assertThat(admin.enabled()).isTrue();
        assertThat(admin.passwordHash()).startsWith("{bcrypt}");
    }

    @Test
    void rejectsPlaceholderPasswordWhenAdminIsMissingAndNoHashIsConfigured() {
        AdminBootstrapper bootstrapper = new AdminBootstrapper(
                userRepository,
                PasswordEncoderFactories.createDelegatingPasswordEncoder(),
                Clock.systemUTC(),
                "placeholder-admin",
                "change-me-in-env",
                ""
        );

        assertThatThrownBy(bootstrapper::bootstrapAdmin)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Admin password must be configured with ADMIN_PASSWORD or ADMIN_PASSWORD_HASH");
    }
}
