package com.mqf.personalplanning.memory.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Repository
public class MemoryEmbeddingRepository {

    private final JdbcClient jdbcClient;

    public MemoryEmbeddingRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void insert(UUID userId, UUID memoryRecordId, float[] vector, String model, OffsetDateTime generatedAt) {
        jdbcClient.sql("""
                        insert into memory_embeddings (memory_record_id, user_id, embedding, model, generated_at)
                        values (:memoryRecordId, :userId, cast(:embedding as vector), :model, :generatedAt)
                        on conflict (memory_record_id)
                        do update set embedding = excluded.embedding,
                                      model = excluded.model,
                                      generated_at = excluded.generated_at
                        where memory_embeddings.user_id = excluded.user_id
                        """)
                .param("memoryRecordId", memoryRecordId)
                .param("userId", userId)
                .param("embedding", toVectorLiteral(vector))
                .param("model", model)
                .param("generatedAt", generatedAt)
                .update();
    }

    private String toVectorLiteral(float[] vector) {
        return IntStream.range(0, vector.length)
                .mapToObj(index -> Float.toString(vector[index]))
                .collect(Collectors.joining(",", "[", "]"));
    }
}
