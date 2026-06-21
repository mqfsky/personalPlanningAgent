package com.mqf.personalplanning.memory.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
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

    public List<SemanticSearchResult> semanticSearch(UUID userId, float[] queryVector, int limit) {
        return jdbcClient.sql("""
                        select me.memory_record_id,
                               me.embedding <=> cast(:queryEmbedding as vector) as distance,
                               1 - (me.embedding <=> cast(:queryEmbedding as vector)) as similarity
                        from memory_embeddings me
                        join memory_records mr
                          on mr.id = me.memory_record_id
                         and mr.user_id = me.user_id
                        where me.user_id = :userId
                          and mr.embedding_status = 'completed'
                        order by me.embedding <=> cast(:queryEmbedding as vector),
                                 mr.occurred_at desc,
                                 mr.created_at desc,
                                 mr.id
                        limit :limit
                        """)
                .param("userId", userId)
                .param("queryEmbedding", toVectorLiteral(queryVector))
                .param("limit", limit)
                .query(this::mapSemanticSearchResult)
                .list();
    }

    private SemanticSearchResult mapSemanticSearchResult(ResultSet resultSet, int rowNumber) throws SQLException {
        return new SemanticSearchResult(
                resultSet.getObject("memory_record_id", UUID.class),
                resultSet.getDouble("similarity"),
                resultSet.getDouble("distance")
        );
    }

    private String toVectorLiteral(float[] vector) {
        return IntStream.range(0, vector.length)
                .mapToObj(index -> Float.toString(vector[index]))
                .collect(Collectors.joining(",", "[", "]"));
    }

    public record SemanticSearchResult(UUID memoryRecordId, double similarity, double distance) {
    }
}
