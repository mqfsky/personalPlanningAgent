package com.mqf.personalplanning.mcp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class McpServerRepositoryTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class, McpServerRepository.class);

    @Test
    void flywayDisabledDoesNotDisableMcpSeed() {
        contextRunner
                .withPropertyValues(
                        "spring.flyway.enabled=false",
                        "app.mcp.seed.enabled=true"
                )
                .run(context -> assertThat(context.getBean(RecordingJdbcClient.class).updates()).isEqualTo(1));
    }

    static class RecordingJdbcClient {

        private final AtomicInteger updates = new AtomicInteger();

        JdbcClient jdbcClient() {
            return (JdbcClient) Proxy.newProxyInstance(
                    JdbcClient.class.getClassLoader(),
                    new Class<?>[]{JdbcClient.class},
                    (proxy, method, args) -> {
                        if ("sql".equals(method.getName())) {
                            return statementSpec();
                        }
                        return null;
                    }
            );
        }

        int updates() {
            return updates.get();
        }

        private JdbcClient.StatementSpec statementSpec() {
            return (JdbcClient.StatementSpec) Proxy.newProxyInstance(
                    JdbcClient.StatementSpec.class.getClassLoader(),
                    new Class<?>[]{JdbcClient.StatementSpec.class},
                    (proxy, method, args) -> {
                        if ("param".equals(method.getName())) {
                            return proxy;
                        }
                        if ("update".equals(method.getName())) {
                            return updates.incrementAndGet();
                        }
                        return null;
                    }
            );
        }
    }

    @Configuration
    static class TestConfig {

        @Bean
        RecordingJdbcClient recordingJdbcClient() {
            return new RecordingJdbcClient();
        }

        @Bean
        JdbcClient jdbcClient(RecordingJdbcClient recordingJdbcClient) {
            return recordingJdbcClient.jdbcClient();
        }
    }
}
