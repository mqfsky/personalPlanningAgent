package com.mqf.personalplanning.common;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class MigrationSqlContractTest {

    @Test
    void memoryRecordTitleAndSummaryAreRequired() throws IOException {
        String normalizedSql = normalizedMigrationSql();

        assertThat(normalizedSql).contains("normalized_title varchar(180) not null");
        assertThat(normalizedSql).contains("summary text not null");
    }

    @Test
    void memoryOwnershipIsEnforcedWithoutChangingRecordTagShape() throws IOException {
        String normalizedSql = normalizedMigrationSql();

        assertThat(normalizedSql).contains("constraint memory_records_id_user_id_unique unique (id, user_id)");
        assertThat(normalizedSql).contains("constraint memory_tags_id_user_id_unique unique (id, user_id)");
        assertThat(normalizedSql).contains(
                "constraint extracted_actions_memory_record_owner_fkey " +
                        "foreign key (memory_record_id, user_id) references memory_records (id, user_id) on delete cascade"
        );
        assertThat(normalizedSql).contains(
                "constraint memory_embeddings_memory_record_owner_fkey " +
                        "foreign key (memory_record_id, user_id) references memory_records (id, user_id) on delete cascade"
        );
        assertThat(normalizedSql).contains(
                "create table memory_record_tags ( memory_record_id uuid not null references memory_records (id) on delete cascade, " +
                        "tag_id uuid not null references memory_tags (id) on delete cascade, primary key (memory_record_id, tag_id) )"
        );
        assertThat(normalizedSql).contains("create function enforce_memory_record_tag_owner()");
        assertThat(normalizedSql).contains("raise exception 'memory record and tag must belong to the same user'");
        assertThat(normalizedSql).contains("create trigger memory_record_tags_owner_check");
        assertThat(normalizedSql).contains("before insert or update on memory_record_tags");
        assertThat(normalizedSql).contains("execute function enforce_memory_record_tag_owner()");
    }

    private String normalizedMigrationSql() throws IOException {
        String migrationSql = Files.readString(Path.of("src/main/resources/db/migration/V1__initial_schema.sql"));
        return migrationSql.toLowerCase().replaceAll("\\s+", " ").trim();
    }
}
