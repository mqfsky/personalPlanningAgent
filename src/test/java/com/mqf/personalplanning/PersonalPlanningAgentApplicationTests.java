package com.mqf.personalplanning;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "app.mcp.seed.enabled=false")
class PersonalPlanningAgentApplicationTests {

    @Test
    void contextLoads() {
    }
}
