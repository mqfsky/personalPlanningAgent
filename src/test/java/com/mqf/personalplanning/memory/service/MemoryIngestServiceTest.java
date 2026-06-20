package com.mqf.personalplanning.memory.service;

import com.mqf.personalplanning.ai.AiExtractionService;
import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.auth.UserRole;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.domain.ActionStatus;
import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.ExtractedActionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.domain.NormalizedTag;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.model.MemoryTag;
import com.mqf.personalplanning.memory.repository.ExtractedActionRepository;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import com.mqf.personalplanning.memory.repository.MemoryTagRepository;
import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemoryIngestServiceTest {

    @Test
    void defaultApplicationConfigurationProvidesDisabledEmbeddingService() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withBean(AiExtractionService.class, () -> rawText -> extractionDraft())
                .withBean(MemoryRepository.class, () -> new MemoryRepository(null, null, null))
                .withBean(MemoryTagRepository.class, () -> new MemoryTagRepository(null))
                .withBean(ExtractedActionRepository.class, () -> new ExtractedActionRepository(null))
                .withBean(Clock.class, () -> Clock.fixed(Instant.parse("2026-06-20T05:00:00Z"), ZoneOffset.UTC))
                .withBean(PlatformTransactionManager.class, MemoryIngestServiceTest::transactionManager)
                .withUserConfiguration(MemoryIngestService.class, NoopEmbeddingApplicationService.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(EmbeddingApplicationService.class))
                            .isInstanceOf(NoopEmbeddingApplicationService.class);
                });
    }

    @Test
    void enabledEmbeddingRequiresApplicationServiceBean() {
        new ApplicationContextRunner()
                .withBean(AiExtractionService.class, () -> rawText -> extractionDraft())
                .withBean(MemoryRepository.class, () -> new MemoryRepository(null, null, null))
                .withBean(MemoryTagRepository.class, () -> new MemoryTagRepository(null))
                .withBean(ExtractedActionRepository.class, () -> new ExtractedActionRepository(null))
                .withBean(Clock.class, () -> Clock.fixed(Instant.parse("2026-06-20T05:00:00Z"), ZoneOffset.UTC))
                .withBean(PlatformTransactionManager.class, MemoryIngestServiceTest::transactionManager)
                .withPropertyValues("app.ai.embedding.enabled=true")
                .withUserConfiguration(MemoryIngestService.class)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(UnsatisfiedDependencyException.class)
                            .hasMessageContaining(EmbeddingApplicationService.class.getName());
                });
    }

    @Test
    void rejectsMissingUserIdBeforeAiExtraction() {
        AtomicInteger extractionCalls = new AtomicInteger();
        MemoryIngestService ingestService = new MemoryIngestService(
                rawText -> {
                    extractionCalls.incrementAndGet();
                    return extractionDraft();
                },
                new MemoryRepository(null, null, null),
                new MemoryTagRepository(null),
                new ExtractedActionRepository(null),
                (userId, memoryRecordId) -> {
                },
                false,
                8,
                5,
                Clock.fixed(Instant.parse("2026-06-20T05:00:00Z"), ZoneOffset.UTC),
                transactionManager()
        );

        assertThatThrownBy(() -> ingestService.ingest(null, "Read a RAG paper", "manual"))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(exception.getMessage()).contains("userId");
                });
        assertThat(extractionCalls).hasValue(0);
    }

    @Test
    void rejectsTooLongSourceBeforeAiExtraction() {
        AtomicInteger extractionCalls = new AtomicInteger();
        MemoryIngestService ingestService = new MemoryIngestService(
                rawText -> {
                    extractionCalls.incrementAndGet();
                    return extractionDraft();
                },
                new MemoryRepository(null, null, null),
                new MemoryTagRepository(null),
                new ExtractedActionRepository(null),
                (userId, memoryRecordId) -> {
                },
                false,
                8,
                5,
                Clock.fixed(Instant.parse("2026-06-20T05:00:00Z"), ZoneOffset.UTC),
                transactionManager()
        );

        assertThatThrownBy(() -> ingestService.ingest(UUID.randomUUID(), "Read a RAG paper", "x".repeat(61)))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(exception.getMessage()).contains("source");
                });
        assertThat(extractionCalls).hasValue(0);
    }

    @Test
    void statusEnumsParseWireValues() {
        assertThat(EmbeddingStatus.fromWireValue("retryable_failed"))
                .isEqualTo(EmbeddingStatus.RETRYABLE_FAILED);
        assertThat(ActionStatus.fromWireValue("dismissed"))
                .isEqualTo(ActionStatus.DISMISSED);
    }

    @Nested
    @Import(MemoryIngestExtractionTestConfig.class)
    @TestPropertySource(properties = "app.ai.embedding.enabled=false")
    class DisabledEmbedding extends PostgresIntegrationTest {

        @Autowired
        UserRepository userRepository;
        @Autowired
        MemoryIngestService ingestService;
        @Autowired
        MemoryRepository memoryRepository;
        @Autowired
        MemoryTagRepository tagRepository;
        @Autowired
        ExtractedActionRepository actionRepository;

        AppUser userA;
        AppUser userB;

        @BeforeEach
        void setUp() {
            userA = insertUser(userRepository, "alice");
            userB = insertUser(userRepository, "bob");
        }

        @Test
        void ingestsMemoryWithTagsActionsDisabledEmbeddingAndUserIsolation() {
            UUID recordId = ingestService.ingest(userA.id(), "Read a RAG paper", "manual").id();

            MemoryRepository.MemoryDetail detail = memoryRepository.findDetail(userA.id(), recordId).orElseThrow();
            MemoryRecord record = detail.record();

            assertThat(record.normalizedTitle()).isEqualTo("Review RAG paper");
            assertThat(record.embeddingStatus()).isEqualTo(EmbeddingStatus.DISABLED);
            assertThat(detail.tags()).extracting(MemoryTag::name)
                    .containsExactlyInAnyOrder("RAG", "interview");
            assertThat(detail.tags()).extracting(MemoryTag::normalizedName)
                    .containsExactlyInAnyOrder("rag", "interview");
            assertThat(memoryRepository.findDetail(userB.id(), recordId)).isEmpty();
            assertThat(tagRepository.findByMemoryId(userB.id(), recordId)).isEmpty();
            assertThat(actionRepository.findByMemoryId(userA.id(), recordId)).hasSize(1);
        }

        @Test
        void defaultsBlankSourceToManual() {
            UUID recordId = ingestService.ingest(userA.id(), "Read a RAG paper", "  ").id();

            MemoryRecord record = memoryRepository.findDetail(userA.id(), recordId).orElseThrow().record();

            assertThat(record.source()).isEqualTo("manual");
        }

        @Test
        void defaultsNullSourceToManual() {
            UUID recordId = ingestService.ingest(userA.id(), "Read a RAG paper", null).id();

            MemoryRecord record = memoryRepository.findDetail(userA.id(), recordId).orElseThrow().record();

            assertThat(record.source()).isEqualTo("manual");
        }

        @Test
        void tagLinkRequiresRecordAndTagOwnedByUser() {
            UUID recordId = ingestService.ingest(userA.id(), "Read a RAG paper", "manual").id();
            MemoryTag userBTag = tagRepository.findOrCreate(
                    userB.id(),
                    new NormalizedTag("RAG", "rag"),
                    OffsetDateTime.parse("2026-06-20T13:00:00+08:00")
            );

            tagRepository.link(userA.id(), recordId, userBTag.id());

            assertThat(tagRepository.findByMemoryId(userA.id(), recordId))
                    .extracting(MemoryTag::id)
                    .doesNotContain(userBTag.id());
        }
    }

    @Nested
    @Import({MemoryIngestExtractionTestConfig.class, CapturingEmbeddingTestConfig.class})
    @TestPropertySource(properties = "app.ai.embedding.enabled=true")
    class EnabledEmbedding extends PostgresIntegrationTest {

        @Autowired
        UserRepository userRepository;
        @Autowired
        MemoryIngestService ingestService;
        @Autowired
        MemoryRepository memoryRepository;
        @Autowired
        CapturingEmbeddingApplicationService embeddingApplicationService;

        @Test
        void enabledEmbeddingIsTriggeredAfterIngestCommits() {
            AppUser user = insertUser(userRepository, "carol");

            UUID recordId = ingestService.ingest(user.id(), "Read a RAG paper", "manual").id();

            MemoryRecord record = memoryRepository.findDetail(user.id(), recordId).orElseThrow().record();
            assertThat(record.embeddingStatus()).isEqualTo(EmbeddingStatus.PENDING);
            assertThat(embeddingApplicationService.userId()).isEqualTo(user.id());
            assertThat(embeddingApplicationService.memoryRecordId()).isEqualTo(recordId);
        }
    }

    @Nested
    @Import({MemoryIngestExtractionTestConfig.class, ThrowingEmbeddingTestConfig.class})
    @TestPropertySource(properties = "app.ai.embedding.enabled=true")
    class FailingEmbedding extends PostgresIntegrationTest {

        @Autowired
        UserRepository userRepository;
        @Autowired
        MemoryIngestService ingestService;
        @Autowired
        MemoryRepository memoryRepository;

        @Test
        void embeddingFailureLeavesMemoryAndMarksRetryableFailure() {
            AppUser user = insertUser(userRepository, "dave");

            UUID recordId = ingestService.ingest(user.id(), "Read a RAG paper", "manual").id();

            MemoryRecord record = memoryRepository.findDetail(user.id(), recordId).orElseThrow().record();
            assertThat(record.rawText()).isEqualTo("Read a RAG paper");
            assertThat(record.embeddingStatus()).isEqualTo(EmbeddingStatus.RETRYABLE_FAILED);
        }
    }

    @Nested
    @Import({MemoryIngestExtractionTestConfig.class, DimensionMismatchEmbeddingTestConfig.class})
    @TestPropertySource(properties = "app.ai.embedding.enabled=true")
    class TerminalEmbeddingFailure extends PostgresIntegrationTest {

        @Autowired
        UserRepository userRepository;
        @Autowired
        MemoryIngestService ingestService;
        @Autowired
        MemoryRepository memoryRepository;

        @Test
        void embeddingDimensionMismatchKeepsFailedStatusFromEmbeddingService() {
            AppUser user = insertUser(userRepository, "erin");

            assertThatThrownBy(() -> ingestService.ingest(user.id(), "Read a RAG paper", "manual"))
                    .isInstanceOfSatisfying(ApiException.class, exception -> {
                        assertThat(exception.errorCode()).isEqualTo(ErrorCode.EMBEDDING_FAILED);
                        assertThat(exception.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                        assertThat(exception.getMessage()).isEqualTo("embedding dimension mismatch");
                    });

            MemoryRecord record = memoryRepository.search(
                    user.id(),
                    new MemoryRepository.MemorySearchCriteria(null, null, null, null, null, 1)
            ).getFirst().record();
            assertThat(record.embeddingStatus()).isEqualTo(EmbeddingStatus.FAILED);
        }
    }

    @Nested
    @Import({MemoryIngestExtractionTestConfig.class, BadGatewayEmbeddingFailureTestConfig.class})
    @TestPropertySource(properties = "app.ai.embedding.enabled=true")
    class BadGatewayEmbeddingFailure extends PostgresIntegrationTest {

        @Autowired
        UserRepository userRepository;
        @Autowired
        MemoryIngestService ingestService;
        @Autowired
        MemoryRepository memoryRepository;

        @Test
        void nonDimensionEmbeddingBadGatewayIsRetryable() {
            AppUser user = insertUser(userRepository, "frank");

            UUID recordId = ingestService.ingest(user.id(), "Read a RAG paper", "manual").id();

            MemoryRecord record = memoryRepository.findDetail(user.id(), recordId).orElseThrow().record();
            assertThat(record.rawText()).isEqualTo("Read a RAG paper");
            assertThat(record.embeddingStatus()).isEqualTo(EmbeddingStatus.RETRYABLE_FAILED);
        }
    }

    private static AppUser insertUser(UserRepository userRepository, String usernamePrefix) {
        OffsetDateTime now = OffsetDateTime.parse("2026-06-20T13:00:00+08:00");
        AppUser user = new AppUser(
                UUID.randomUUID(),
                usernamePrefix + "-" + UUID.randomUUID(),
                "{noop}pw",
                UserRole.ADMIN,
                true,
                now,
                now
        );
        userRepository.insert(user);
        return user;
    }

    private static PlatformTransactionManager transactionManager() {
        return new AbstractPlatformTransactionManager() {
            @Override
            protected Object doGetTransaction() {
                return new Object();
            }

            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {
            }

            @Override
            protected void doCommit(DefaultTransactionStatus status) {
            }

            @Override
            protected void doRollback(DefaultTransactionStatus status) {
            }
        };
    }

    static MemoryExtractionDraft extractionDraft() {
        return new MemoryExtractionDraft(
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

@TestConfiguration
class MemoryIngestExtractionTestConfig {

    @Bean
    AiExtractionService aiExtractionService() {
        return rawText -> MemoryIngestServiceTest.extractionDraft();
    }
}

@TestConfiguration
class CapturingEmbeddingTestConfig {

    @Bean
    CapturingEmbeddingApplicationService embeddingApplicationService() {
        return new CapturingEmbeddingApplicationService();
    }
}

class CapturingEmbeddingApplicationService implements EmbeddingApplicationService {

    private final AtomicReference<UUID> userId = new AtomicReference<>();
    private final AtomicReference<UUID> memoryRecordId = new AtomicReference<>();

    @Override
    public void generateForMemory(UUID userId, UUID memoryRecordId) {
        this.userId.set(userId);
        this.memoryRecordId.set(memoryRecordId);
    }

    UUID userId() {
        return userId.get();
    }

    UUID memoryRecordId() {
        return memoryRecordId.get();
    }
}

@TestConfiguration
class ThrowingEmbeddingTestConfig {

    @Bean
    EmbeddingApplicationService embeddingApplicationService() {
        return (userId, memoryRecordId) -> {
            throw new IllegalStateException("embedding backend unavailable");
        };
    }
}

@TestConfiguration
class DimensionMismatchEmbeddingTestConfig {

    @Bean
    EmbeddingApplicationService embeddingApplicationService(
            MemoryRepository memoryRepository,
            PlatformTransactionManager transactionManager
    ) {
        TransactionTemplate terminalFailureTransaction = new TransactionTemplate(transactionManager);
        terminalFailureTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return (userId, memoryRecordId) -> {
            terminalFailureTransaction.executeWithoutResult(status ->
                    memoryRepository.updateEmbeddingStatus(userId, memoryRecordId, EmbeddingStatus.FAILED)
            );
            throw new ApiException(
                    ErrorCode.EMBEDDING_FAILED,
                    HttpStatus.BAD_GATEWAY,
                    "embedding dimension mismatch"
            );
        };
    }
}

@TestConfiguration
class BadGatewayEmbeddingFailureTestConfig {

    @Bean
    EmbeddingApplicationService embeddingApplicationService() {
        return (userId, memoryRecordId) -> {
            throw new ApiException(
                    ErrorCode.EMBEDDING_FAILED,
                    HttpStatus.BAD_GATEWAY,
                    "embedding service down"
            );
        };
    }
}
