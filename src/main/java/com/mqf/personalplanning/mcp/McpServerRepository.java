package com.mqf.personalplanning.mcp;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class McpServerRepository {

    private final JdbcClient jdbcClient;
    private final boolean schemaBootstrapEnabled;

    public McpServerRepository(
            JdbcClient jdbcClient,
            @Value("${spring.flyway.enabled:true}") boolean schemaBootstrapEnabled
    ) {
        this.jdbcClient = jdbcClient;
        this.schemaBootstrapEnabled = schemaBootstrapEnabled;
    }

    @PostConstruct
    void ensureMockLocalServer() {
        if (!schemaBootstrapEnabled) {
            return;
        }

        jdbcClient.sql("""
                        insert into mcp_servers (id, name, endpoint, enabled, config_json)
                        values (:id, 'mock-local', 'mock://local', true, '{}'::jsonb)
                        on conflict (name) do update
                        set endpoint = excluded.endpoint,
                            enabled = excluded.enabled,
                            config_json = excluded.config_json,
                            updated_at = now()
                        """)
                .param("id", UUID.randomUUID())
                .update();
    }

    public List<McpServer> findEnabled() {
        return jdbcClient.sql("""
                        select id, name, endpoint, enabled, config_json::text as config_json, created_at, updated_at
                        from mcp_servers
                        where enabled = true
                        order by name
                        """)
                .query(McpServer.class)
                .list();
    }
}
