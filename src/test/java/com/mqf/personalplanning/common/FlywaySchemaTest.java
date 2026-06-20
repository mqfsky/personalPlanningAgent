package com.mqf.personalplanning.common;

import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

class FlywaySchemaTest extends PostgresIntegrationTest {

    @Autowired
    JdbcClient jdbcClient;

    @Test
    void flywayCreatesCoreTablesAndVectorExtension() {
        Integer tableCount = jdbcClient.sql("""
            select count(*)
            from information_schema.tables
            where table_schema = 'public'
              and table_name in (
                'users',
                'memory_records',
                'memory_tags',
                'memory_record_tags',
                'extracted_actions',
                'memory_embeddings',
                'skills',
                'skill_invocations',
                'mcp_servers',
                'mcp_tool_invocations'
              )
            """).query(Integer.class).single();

        Integer vectorCount = jdbcClient.sql("""
            select count(*)
            from pg_extension
            where extname = 'vector'
            """).query(Integer.class).single();

        assertThat(tableCount).isEqualTo(10);
        assertThat(vectorCount).isEqualTo(1);
    }
}
