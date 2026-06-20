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

class MemoryEmbeddingRepositoryTest extends PostgresIntegrationTest {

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

    private static float[] vector(float value) {
        float[] vector = new float[1536];
        vector[0] = value;
        return vector;
    }

    private record StoredEmbedding(UUID userId, String model, OffsetDateTime generatedAt) {
    }
}
