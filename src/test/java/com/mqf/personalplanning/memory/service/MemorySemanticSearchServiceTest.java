package com.mqf.personalplanning.memory.service;

import com.mqf.personalplanning.ai.EmbeddingPort;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.domain.ActionStatus;
import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.model.ExtractedAction;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.model.MemoryTag;
import com.mqf.personalplanning.memory.repository.MemoryEmbeddingRepository;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemorySemanticSearchServiceTest {

    @Test
    void embedsTrimmedQueryAndReturnsMemoryDetailsWithScores() {
        UUID userId = UUID.randomUUID();
        UUID memoryId = UUID.randomUUID();
        CapturingEmbeddingPort embeddingPort = new CapturingEmbeddingPort(vector(0.2f));
        StubEmbeddingRepository embeddingRepository = new StubEmbeddingRepository(List.of(
                new MemoryEmbeddingRepository.SemanticSearchResult(memoryId, 0.92, 0.08)
        ));
        StubMemoryRepository memoryRepository = new StubMemoryRepository();
        memoryRepository.add(detail(userId, memoryId));
        MemorySemanticSearchService service = service(embeddingPort, embeddingRepository, memoryRepository);

        List<MemorySemanticSearchService.SemanticMemory> results = service.search(
                userId,
                "  RAG interview recap  ",
                null
        );

        assertThat(embeddingPort.text()).isEqualTo("RAG interview recap");
        assertThat(embeddingRepository.userId()).isEqualTo(userId);
        assertThat(embeddingRepository.queryVector()).containsExactly(vector(0.2f));
        assertThat(embeddingRepository.limit()).isEqualTo(10);
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().detail().record().id()).isEqualTo(memoryId);
        assertThat(results.getFirst().detail().tags()).extracting(MemoryTag::name)
                .containsExactly("RAG");
        assertThat(results.getFirst().detail().actions()).extracting(ExtractedAction::title)
                .containsExactly("Write paper notes");
        assertThat(results.getFirst().similarity()).isEqualTo(0.92);
        assertThat(results.getFirst().distance()).isEqualTo(0.08);
    }

    @Test
    void clampsLimitToFifty() {
        UUID userId = UUID.randomUUID();
        StubEmbeddingRepository embeddingRepository = new StubEmbeddingRepository(List.of());
        MemorySemanticSearchService service = service(
                new CapturingEmbeddingPort(vector(0.3f)),
                embeddingRepository,
                new StubMemoryRepository()
        );

        service.search(userId, "RAG interview recap", 80);

        assertThat(embeddingRepository.limit()).isEqualTo(50);
    }

    @Test
    void rejectsBlankQueryBeforeCallingEmbeddingProvider() {
        CapturingEmbeddingPort embeddingPort = new CapturingEmbeddingPort(vector(0.4f));
        MemorySemanticSearchService service = service(
                embeddingPort,
                new StubEmbeddingRepository(List.of()),
                new StubMemoryRepository()
        );

        assertThatThrownBy(() -> service.search(UUID.randomUUID(), "   ", 10))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(exception.getMessage()).isEqualTo("query must not be blank");
                });
        assertThat(embeddingPort.text()).isNull();
    }

    @Test
    void rejectsNonPositiveLimitBeforeCallingEmbeddingProvider() {
        CapturingEmbeddingPort embeddingPort = new CapturingEmbeddingPort(vector(0.5f));
        MemorySemanticSearchService service = service(
                embeddingPort,
                new StubEmbeddingRepository(List.of()),
                new StubMemoryRepository()
        );

        assertThatThrownBy(() -> service.search(UUID.randomUUID(), "RAG interview recap", 0))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(exception.getMessage()).isEqualTo("limit must be positive");
                });
        assertThat(embeddingPort.text()).isNull();
    }

    @Test
    void convertsEmbeddingProviderFailureToStableApiException() {
        MemorySemanticSearchService service = new MemorySemanticSearchService(
                Optional.of(text -> {
                    throw new IllegalStateException("provider unavailable");
                }),
                new StubEmbeddingRepository(List.of()),
                new StubMemoryRepository(),
                1536
        );

        assertThatThrownBy(() -> service.search(UUID.randomUUID(), "RAG interview recap", 10))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.EMBEDDING_FAILED);
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(exception.getMessage()).isEqualTo("Query embedding failed");
                });
    }

    @Test
    void rejectsMissingEmbeddingProviderWithStableApiException() {
        MemorySemanticSearchService service = new MemorySemanticSearchService(
                Optional.empty(),
                new StubEmbeddingRepository(List.of()),
                new StubMemoryRepository(),
                1536
        );

        assertThatThrownBy(() -> service.search(UUID.randomUUID(), "RAG interview recap", 10))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.EMBEDDING_FAILED);
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(exception.getMessage()).isEqualTo("Query embedding failed");
                });
    }

    @Test
    void rejectsQueryEmbeddingDimensionMismatch() {
        MemorySemanticSearchService service = service(
                new CapturingEmbeddingPort(new float[]{1.0f, 2.0f}),
                new StubEmbeddingRepository(List.of()),
                new StubMemoryRepository()
        );

        assertThatThrownBy(() -> service.search(UUID.randomUUID(), "RAG interview recap", 10))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.EMBEDDING_FAILED);
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(exception.getMessage()).isEqualTo("Query embedding failed");
                });
    }

    private static MemorySemanticSearchService service(
            EmbeddingPort embeddingPort,
            StubEmbeddingRepository embeddingRepository,
            StubMemoryRepository memoryRepository
    ) {
        return new MemorySemanticSearchService(Optional.of(embeddingPort), embeddingRepository, memoryRepository, 1536);
    }

    private static MemoryRepository.MemoryDetail detail(UUID userId, UUID memoryId) {
        OffsetDateTime now = OffsetDateTime.parse("2026-06-20T13:00:00+08:00");
        MemoryRecord record = new MemoryRecord(
                memoryId,
                userId,
                "Read a RAG paper",
                "Review RAG paper",
                "Read and summarize a RAG paper.",
                MemoryType.LEARNING,
                now,
                "manual",
                EmbeddingStatus.COMPLETED,
                now,
                now
        );
        MemoryTag tag = new MemoryTag(UUID.randomUUID(), userId, "RAG", "rag", now);
        ExtractedAction action = new ExtractedAction(
                UUID.randomUUID(),
                userId,
                memoryId,
                "Write paper notes",
                now.plusDays(1),
                true,
                ActionStatus.OPEN,
                now,
                now
        );
        return new MemoryRepository.MemoryDetail(record, List.of(tag), List.of(action));
    }

    private static float[] vector(float value) {
        float[] vector = new float[1536];
        vector[0] = value;
        return vector;
    }

    private static final class CapturingEmbeddingPort implements EmbeddingPort {

        private final float[] vector;
        private String text;

        private CapturingEmbeddingPort(float[] vector) {
            this.vector = vector;
        }

        @Override
        public float[] embed(String text) {
            this.text = text;
            return vector;
        }

        private String text() {
            return text;
        }
    }

    private static final class StubEmbeddingRepository extends MemoryEmbeddingRepository {

        private final List<SemanticSearchResult> results;
        private UUID userId;
        private float[] queryVector;
        private int limit;

        private StubEmbeddingRepository(List<SemanticSearchResult> results) {
            super(null);
            this.results = results;
        }

        @Override
        public List<SemanticSearchResult> semanticSearch(UUID userId, float[] queryVector, int limit) {
            this.userId = userId;
            this.queryVector = queryVector;
            this.limit = limit;
            return results;
        }

        private UUID userId() {
            return userId;
        }

        private float[] queryVector() {
            return queryVector;
        }

        private int limit() {
            return limit;
        }
    }

    private static final class StubMemoryRepository extends MemoryRepository {

        private final Map<UUID, MemoryDetail> details = new HashMap<>();

        private StubMemoryRepository() {
            super(null, null, null);
        }

        private void add(MemoryDetail detail) {
            details.put(detail.record().id(), detail);
        }

        @Override
        public Optional<MemoryDetail> findDetail(UUID userId, UUID recordId) {
            MemoryDetail detail = details.get(recordId);
            if (detail == null || !detail.record().userId().equals(userId)) {
                return Optional.empty();
            }
            return Optional.of(detail);
        }
    }
}
