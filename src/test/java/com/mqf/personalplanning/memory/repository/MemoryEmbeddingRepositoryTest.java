package com.mqf.personalplanning.memory.repository;

import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.auth.UserRole;
import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

class MemoryEmbeddingRepositoryTest extends PostgresIntegrationTest {

    @Test
    void semanticSearchReturnsNearestCompletedEmbeddingsForCurrentUserOnly(
            @Autowired UserRepository userRepository,
            @Autowired MemoryRepository memoryRepository,
            @Autowired MemoryEmbeddingRepository embeddingRepository
    ) {
        OffsetDateTime now = OffsetDateTime.parse("2026-06-20T13:00:00+08:00");
        AppUser owner = user("semantic-owner", now);
        AppUser otherUser = user("semantic-other", now);
        userRepository.insert(owner);
        userRepository.insert(otherUser);

        UUID exactId = insertMemory(memoryRepository, owner.id(), "Exact RAG match", EmbeddingStatus.COMPLETED, now);
        UUID relatedId = insertMemory(memoryRepository, owner.id(), "Related RAG note", EmbeddingStatus.COMPLETED, now.plusMinutes(1));
        UUID missingEmbeddingId = insertMemory(memoryRepository, owner.id(), "No vector", EmbeddingStatus.COMPLETED, now.plusMinutes(2));
        UUID pendingId = insertMemory(memoryRepository, owner.id(), "Pending vector", EmbeddingStatus.PENDING, now.plusMinutes(3));
        UUID otherUserId = insertMemory(memoryRepository, otherUser.id(), "Other user exact match", EmbeddingStatus.COMPLETED, now);

        embeddingRepository.insert(owner.id(), exactId, vector(1.0f, 0.0f), "model-a", now);
        embeddingRepository.insert(owner.id(), relatedId, vector(0.9f, 0.1f), "model-a", now);
        embeddingRepository.insert(owner.id(), pendingId, vector(1.0f, 0.0f), "model-a", now);
        embeddingRepository.insert(otherUser.id(), otherUserId, vector(1.0f, 0.0f), "model-a", now);

        var results = embeddingRepository.semanticSearch(owner.id(), vector(1.0f, 0.0f), 10);

        assertThat(results).extracting(MemoryEmbeddingRepository.SemanticSearchResult::memoryRecordId)
                .containsExactly(exactId, relatedId);
        assertThat(results).extracting(MemoryEmbeddingRepository.SemanticSearchResult::memoryRecordId)
                .doesNotContain(missingEmbeddingId, pendingId, otherUserId);
        assertThat(results.getFirst().distance()).isCloseTo(0.0, offset(0.000001));
        assertThat(results.getFirst().similarity()).isCloseTo(1.0, offset(0.000001));
    }

    @Test
    void upsertWithWrongOwnerDoesNotOverwriteExistingEmbedding(
            @Autowired UserRepository userRepository,
            @Autowired MemoryRepository memoryRepository,
            @Autowired MemoryEmbeddingRepository embeddingRepository,
            @Autowired JdbcClient jdbcClient
    ) {
        OffsetDateTime now = OffsetDateTime.parse("2026-06-20T13:00:00+08:00");
        AppUser owner = user("owner", now);
        AppUser otherUser = user("other", now);
        userRepository.insert(owner);
        userRepository.insert(otherUser);

        UUID recordId = UUID.randomUUID();
        memoryRepository.insert(new MemoryRecord(
                recordId,
                owner.id(),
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
        embeddingRepository.insert(owner.id(), recordId, vector(1.0f), "model-a", now);

        embeddingRepository.insert(otherUser.id(), recordId, vector(2.0f), "model-b", now.plusMinutes(5));

        StoredEmbedding stored = jdbcClient.sql("""
                        select user_id, model, generated_at
                        from memory_embeddings
                        where memory_record_id = :recordId
                        """)
                .param("recordId", recordId)
                .query((resultSet, rowNumber) -> new StoredEmbedding(
                        resultSet.getObject("user_id", UUID.class),
                        resultSet.getString("model"),
                        resultSet.getObject("generated_at", OffsetDateTime.class)
                ))
                .single();

        assertThat(stored.userId()).isEqualTo(owner.id());
        assertThat(stored.model()).isEqualTo("model-a");
        assertThat(stored.generatedAt()).isEqualTo(now);
    }

    private static AppUser user(String prefix, OffsetDateTime now) {
        return new AppUser(
                UUID.randomUUID(),
                prefix + "-" + UUID.randomUUID(),
                "{noop}pw",
                UserRole.ADMIN,
                true,
                now,
                now
        );
    }

    private static UUID insertMemory(
            MemoryRepository memoryRepository,
            UUID userId,
            String title,
            EmbeddingStatus embeddingStatus,
            OffsetDateTime occurredAt
    ) {
        UUID recordId = UUID.randomUUID();
        memoryRepository.insert(new MemoryRecord(
                recordId,
                userId,
                title,
                title,
                "summary for " + title,
                MemoryType.OTHER,
                occurredAt,
                "manual",
                embeddingStatus,
                occurredAt,
                occurredAt
        ));
        return recordId;
    }

    private static float[] vector(float value) {
        return vector(value, 0.0f);
    }

    private static float[] vector(float first, float second) {
        float[] vector = new float[1536];
        vector[0] = first;
        vector[1] = second;
        return vector;
    }

    private record StoredEmbedding(UUID userId, String model, OffsetDateTime generatedAt) {
    }
}
