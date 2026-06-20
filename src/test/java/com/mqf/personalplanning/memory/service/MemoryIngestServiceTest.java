package com.mqf.personalplanning.memory.service;

import com.mqf.personalplanning.ai.AiExtractionService;
import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.auth.UserRole;
import com.mqf.personalplanning.memory.domain.ExtractedActionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.repository.ExtractedActionRepository;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Import(MemoryIngestServiceTest.TestConfig.class)
@TestPropertySource(properties = "app.ai.embedding.enabled=false")
class MemoryIngestServiceTest extends PostgresIntegrationTest {

    @Autowired
    UserRepository userRepository;
    @Autowired
    MemoryIngestService ingestService;
    @Autowired
    MemoryRepository memoryRepository;
    @Autowired
    ExtractedActionRepository actionRepository;

    @Test
    void ingestsMemoryWithTagsActionsAndUserIsolation() {
        AppUser userA = insertUser("alice");
        AppUser userB = insertUser("bob");

        UUID recordId = ingestService.ingest(userA.id(), "Read a RAG paper", "manual").id();

        MemoryRecord record = memoryRepository.findDetail(userA.id(), recordId).orElseThrow().record();

        assertThat(record.normalizedTitle()).isEqualTo("Review RAG paper");
        assertThat(memoryRepository.findDetail(userB.id(), recordId)).isEmpty();
        assertThat(actionRepository.findByMemoryId(userA.id(), recordId)).hasSize(1);
    }

    private AppUser insertUser(String username) {
        OffsetDateTime now = OffsetDateTime.parse("2026-06-20T13:00:00+08:00");
        AppUser user = new AppUser(UUID.randomUUID(), username, "{noop}pw", UserRole.ADMIN, true, now, now);
        userRepository.insert(user);
        return user;
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        AiExtractionService aiExtractionService() {
            return rawText -> new MemoryExtractionDraft(
                    "Review RAG paper",
                    "Read and summarize a RAG paper.",
                    MemoryType.LEARNING,
                    OffsetDateTime.parse("2026-06-20T13:00:00+08:00"),
                    List.of("RAG", "interview"),
                    List.of(new ExtractedActionDraft(
                            "Write paper notes",
                            OffsetDateTime.parse("2026-06-21T10:00:00+08:00"),
                            true
                    ))
            );
        }
    }
}
