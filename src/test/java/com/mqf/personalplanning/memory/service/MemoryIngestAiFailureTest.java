package com.mqf.personalplanning.memory.service;

import com.mqf.personalplanning.ai.AiExtractionService;
import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.auth.UserRole;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.repository.ExtractedActionRepository;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(MemoryIngestAiFailureTest.FailingAiConfig.class)
@TestPropertySource(properties = "app.ai.embedding.enabled=false")
class MemoryIngestAiFailureTest extends PostgresIntegrationTest {

    @Test
    void aiExtractionFailureDoesNotPersistPartialMemory(
            @Autowired UserRepository userRepository,
            @Autowired MemoryIngestService ingestService,
            @Autowired MemoryRepository memoryRepository,
            @Autowired ExtractedActionRepository actionRepository
    ) {
        AppUser user = insertUser(userRepository);

        assertThatThrownBy(() -> ingestService.ingest(user.id(), "Read a RAG paper", "manual"))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.AI_EXTRACTION_FAILED);
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                });

        assertThat(memoryRepository.search(
                user.id(),
                new MemoryRepository.MemorySearchCriteria(null, null, null, null, null, 10)
        )).isEmpty();
        assertThat(actionRepository.search(
                user.id(),
                new ExtractedActionRepository.ActionSearchCriteria(null, null, null, null, 10)
        )).isEmpty();
    }

    private static AppUser insertUser(UserRepository userRepository) {
        OffsetDateTime now = OffsetDateTime.parse("2026-06-20T13:00:00+08:00");
        AppUser user = new AppUser(
                UUID.randomUUID(),
                "ai-failure-" + UUID.randomUUID(),
                "{noop}pw",
                UserRole.ADMIN,
                true,
                now,
                now
        );
        userRepository.insert(user);
        return user;
    }

    @TestConfiguration
    static class FailingAiConfig {

        @Bean
        @Primary
        AiExtractionService aiExtractionService() {
            return rawText -> {
                throw new ApiException(
                        ErrorCode.AI_EXTRACTION_FAILED,
                        HttpStatus.BAD_GATEWAY,
                        "model unavailable"
                );
            };
        }
    }
}
