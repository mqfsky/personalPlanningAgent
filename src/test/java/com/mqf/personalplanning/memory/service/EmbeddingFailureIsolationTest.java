package com.mqf.personalplanning.memory.service;

import com.mqf.personalplanning.ai.EmbeddingPort;
import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.auth.UserRole;
import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Import(EmbeddingFailureIsolationTest.FailingEmbeddingConfig.class)
@TestPropertySource(properties = "app.ai.embedding.enabled=true")
class EmbeddingFailureIsolationTest extends PostgresIntegrationTest {

    @Test
    void embeddingFailureMarksRecordRetryableWithoutDeletingMemory(
            @Autowired UserRepository userRepository,
            @Autowired MemoryRepository memoryRepository,
            @Autowired EmbeddingApplicationService embeddingApplicationService
    ) {
        OffsetDateTime now = OffsetDateTime.parse("2026-06-20T13:00:00+08:00");
        AppUser user = new AppUser(UUID.randomUUID(), "embed-user", "{noop}pw", UserRole.ADMIN, true, now, now);
        userRepository.insert(user);

        UUID recordId = UUID.randomUUID();
        memoryRepository.insert(new MemoryRecord(
                recordId,
                user.id(),
                "raw",
                "title",
                "summary",
                MemoryType.OTHER,
                now,
                "manual",
                EmbeddingStatus.PENDING,
                now,
                now
        ));

        embeddingApplicationService.generateForMemory(user.id(), recordId);

        MemoryRecord record = memoryRepository.findDetail(user.id(), recordId).orElseThrow().record();
        assertThat(record.embeddingStatus()).isEqualTo(EmbeddingStatus.RETRYABLE_FAILED);
    }

    @TestConfiguration
    static class FailingEmbeddingConfig {
        @Bean
        EmbeddingPort embeddingPort() {
            return text -> {
                throw new RuntimeException("embedding service down");
            };
        }
    }
}
