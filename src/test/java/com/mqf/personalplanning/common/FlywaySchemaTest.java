package com.mqf.personalplanning.common;

import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    @Test
    void flywayCreatesV1ColumnsConstraintsAndIndexes() {
        Map<String, ColumnDefinition> columns = columnsByName();

        assertColumn(columns, "users", "id", "uuid", null, false);
        assertColumn(columns, "users", "username", "varchar", 80, false);
        assertColumn(columns, "users", "password_hash", "varchar", 255, false);
        assertColumn(columns, "users", "role", "varchar", 40, false);
        assertColumn(columns, "users", "enabled", "bool", null, false);
        assertThat(columns).doesNotContainKey("users.display_name");

        assertColumn(columns, "memory_records", "id", "uuid", null, false);
        assertColumn(columns, "memory_records", "user_id", "uuid", null, false);
        assertColumn(columns, "memory_records", "raw_text", "text", null, false);
        assertColumn(columns, "memory_records", "normalized_title", "varchar", 180, false);
        assertColumn(columns, "memory_records", "summary", "text", null, false);
        assertColumn(columns, "memory_records", "type", "varchar", 40, false);
        assertColumn(columns, "memory_records", "source", "varchar", 60, false);
        assertColumn(columns, "memory_records", "embedding_status", "varchar", 40, false);
        assertThat(columns).doesNotContainKeys("memory_records.title", "memory_records.content");

        assertColumn(columns, "memory_tags", "id", "uuid", null, false);
        assertColumn(columns, "memory_tags", "user_id", "uuid", null, false);
        assertColumn(columns, "memory_tags", "name", "varchar", 80, false);
        assertColumn(columns, "memory_tags", "normalized_name", "varchar", 80, false);

        assertColumn(columns, "memory_record_tags", "memory_record_id", "uuid", null, false);
        assertColumn(columns, "memory_record_tags", "tag_id", "uuid", null, false);
        assertThat(columns).doesNotContainKeys(
                "memory_record_tags.id",
                "memory_record_tags.user_id",
                "memory_record_tags.memory_tag_id"
        );

        assertColumn(columns, "extracted_actions", "id", "uuid", null, false);
        assertColumn(columns, "extracted_actions", "user_id", "uuid", null, false);
        assertColumn(columns, "extracted_actions", "memory_record_id", "uuid", null, false);
        assertColumn(columns, "extracted_actions", "title", "varchar", 180, false);
        assertColumn(columns, "extracted_actions", "reminder_intent", "bool", null, false);
        assertColumn(columns, "extracted_actions", "status", "varchar", 40, false);

        assertColumn(columns, "memory_embeddings", "memory_record_id", "uuid", null, false);
        assertColumn(columns, "memory_embeddings", "user_id", "uuid", null, false);
        assertColumn(columns, "memory_embeddings", "embedding", "vector", null, false);
        assertColumn(columns, "memory_embeddings", "model", "varchar", 120, false);
        assertColumn(columns, "memory_embeddings", "generated_at", "timestamptz", null, false);
        assertThat(columns).doesNotContainKeys("memory_embeddings.id", "memory_embeddings.created_at");

        assertColumn(columns, "skills", "id", "uuid", null, false);
        assertColumn(columns, "skills", "name", "varchar", 120, false);
        assertColumn(columns, "skills", "description", "text", null, false);
        assertColumn(columns, "skills", "enabled", "bool", null, false);
        assertColumn(columns, "skills", "config_json", "jsonb", null, false);
        assertThat(columns).doesNotContainKey("skills.user_id");

        assertColumn(columns, "skill_invocations", "id", "uuid", null, false);
        assertColumn(columns, "skill_invocations", "user_id", "uuid", null, true);
        assertColumn(columns, "skill_invocations", "skill_name", "varchar", 120, false);
        assertColumn(columns, "skill_invocations", "input_json", "jsonb", null, false);
        assertColumn(columns, "skill_invocations", "output_json", "jsonb", null, true);
        assertColumn(columns, "skill_invocations", "success", "bool", null, false);
        assertColumn(columns, "skill_invocations", "error_code", "varchar", 80, true);
        assertColumn(columns, "skill_invocations", "error_message", "text", null, true);
        assertThat(columns).doesNotContainKeys("skill_invocations.skill_id", "skill_invocations.input", "skill_invocations.output");

        assertColumn(columns, "mcp_servers", "id", "uuid", null, false);
        assertColumn(columns, "mcp_servers", "name", "varchar", 120, false);
        assertColumn(columns, "mcp_servers", "endpoint", "varchar", 500, false);
        assertColumn(columns, "mcp_servers", "enabled", "bool", null, false);
        assertColumn(columns, "mcp_servers", "config_json", "jsonb", null, false);
        assertThat(columns).doesNotContainKeys("mcp_servers.user_id", "mcp_servers.url");

        assertColumn(columns, "mcp_tool_invocations", "id", "uuid", null, false);
        assertColumn(columns, "mcp_tool_invocations", "user_id", "uuid", null, true);
        assertColumn(columns, "mcp_tool_invocations", "tool_name", "varchar", 160, false);
        assertColumn(columns, "mcp_tool_invocations", "input_json", "jsonb", null, false);
        assertColumn(columns, "mcp_tool_invocations", "output_json", "jsonb", null, true);
        assertColumn(columns, "mcp_tool_invocations", "success", "bool", null, false);
        assertColumn(columns, "mcp_tool_invocations", "error_code", "varchar", 80, true);
        assertColumn(columns, "mcp_tool_invocations", "error_message", "text", null, true);
        assertThat(columns).doesNotContainKeys(
                "mcp_tool_invocations.mcp_server_id",
                "mcp_tool_invocations.request",
                "mcp_tool_invocations.response"
        );

        assertThat(constraintDefinition("memory_record_tags_pkey"))
                .contains("PRIMARY KEY (memory_record_id, tag_id)");
        assertThat(constraintDefinition("memory_embeddings_pkey"))
                .contains("PRIMARY KEY (memory_record_id)");
        assertThat(constraintDefinition("memory_records_id_user_id_unique"))
                .contains("UNIQUE (id, user_id)");
        assertThat(constraintDefinition("memory_tags_id_user_id_unique"))
                .contains("UNIQUE (id, user_id)");
        assertThat(constraintDefinition("memory_tags_user_normalized_name_unique"))
                .contains("UNIQUE (user_id, normalized_name)");
        assertThat(constraintDefinition("extracted_actions_memory_record_owner_fkey"))
                .contains("FOREIGN KEY (memory_record_id, user_id)")
                .contains("REFERENCES memory_records(id, user_id)")
                .contains("ON DELETE CASCADE");
        assertThat(constraintDefinition("memory_embeddings_memory_record_owner_fkey"))
                .contains("FOREIGN KEY (memory_record_id, user_id)")
                .contains("REFERENCES memory_records(id, user_id)")
                .contains("ON DELETE CASCADE");
        assertThat(constraintDefinition("skill_invocations_user_id_fkey"))
                .contains("FOREIGN KEY (user_id)")
                .contains("ON DELETE SET NULL");
        assertThat(constraintDefinition("mcp_tool_invocations_user_id_fkey"))
                .contains("FOREIGN KEY (user_id)")
                .contains("ON DELETE SET NULL");
        assertThat(functionCount("enforce_memory_record_tag_owner")).isEqualTo(1);
        assertThat(triggerCount("memory_record_tags_owner_check", "memory_record_tags")).isEqualTo(1);

        assertThat(indexDefinition("memory_record_tags_tag_idx"))
                .contains("USING btree (tag_id)");
        assertThat(indexDefinition("skill_invocations_name_created_idx"))
                .contains("USING btree (skill_name, created_at DESC)");
        assertThat(indexDefinition("mcp_tool_invocations_tool_created_idx"))
                .contains("USING btree (tool_name, created_at DESC)");
    }

    private Map<String, ColumnDefinition> columnsByName() {
        return jdbcClient.sql("""
            select table_name,
                   column_name,
                   udt_name,
                   character_maximum_length,
                   is_nullable
            from information_schema.columns
            where table_schema = 'public'
            """).query((rs, rowNum) -> new ColumnDefinition(
                rs.getString("table_name"),
                rs.getString("column_name"),
                rs.getString("udt_name"),
                rs.getObject("character_maximum_length", Integer.class),
                "YES".equals(rs.getString("is_nullable"))
        )).list().stream()
                .collect(Collectors.toMap(ColumnDefinition::qualifiedName, Function.identity()));
    }

    private void assertColumn(
            Map<String, ColumnDefinition> columns,
            String tableName,
            String columnName,
            String udtName,
            Integer maximumLength,
            boolean nullable
    ) {
        assertThat(columns)
                .as("column %s.%s", tableName, columnName)
                .containsKey(tableName + "." + columnName);
        ColumnDefinition column = columns.get(tableName + "." + columnName);
        assertThat(column.udtName()).as(column.qualifiedName() + " type").isEqualTo(udtName);
        assertThat(column.maximumLength()).as(column.qualifiedName() + " length").isEqualTo(maximumLength);
        assertThat(column.nullable()).as(column.qualifiedName() + " nullable").isEqualTo(nullable);
    }

    private String constraintDefinition(String constraintName) {
        return jdbcClient.sql("""
            select pg_get_constraintdef(oid)
            from pg_constraint
            where conname = :constraintName
            """).param("constraintName", constraintName)
                .query(String.class)
                .single();
    }

    private String indexDefinition(String indexName) {
        return jdbcClient.sql("""
            select indexdef
            from pg_indexes
            where schemaname = 'public'
              and indexname = :indexName
            """).param("indexName", indexName)
                .query(String.class)
                .single();
    }

    private Integer functionCount(String functionName) {
        return jdbcClient.sql("""
            select count(*)
            from pg_proc
            where proname = :functionName
            """).param("functionName", functionName)
                .query(Integer.class)
                .single();
    }

    private Integer triggerCount(String triggerName, String tableName) {
        return jdbcClient.sql("""
            select count(*)
            from pg_trigger t
            join pg_class c on c.oid = t.tgrelid
            where not t.tgisinternal
              and t.tgname = :triggerName
              and c.relname = :tableName
            """).param("triggerName", triggerName)
                .param("tableName", tableName)
                .query(Integer.class)
                .single();
    }

    private record ColumnDefinition(
            String tableName,
            String columnName,
            String udtName,
            Integer maximumLength,
            boolean nullable
    ) {
        String qualifiedName() {
            return tableName + "." + columnName;
        }
    }
}
