package com.mqf.personalplanning.auth;

import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThat;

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
}
