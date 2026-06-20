package com.mqf.personalplanning.common;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class MigrationSqlContractTest {

    @Test
    void memoryRecordTitleAndSummaryAreRequired() throws IOException {
        String migrationSql = Files.readString(Path.of("src/main/resources/db/migration/V1__initial_schema.sql"));
        String normalizedSql = migrationSql.toLowerCase().replaceAll("\\s+", " ");

        assertThat(normalizedSql).contains("normalized_title varchar(180) not null");
        assertThat(normalizedSql).contains("summary text not null");
    }
}
