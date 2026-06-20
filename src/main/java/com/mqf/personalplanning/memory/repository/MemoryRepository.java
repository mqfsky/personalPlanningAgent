package com.mqf.personalplanning.memory.repository;

import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.model.ExtractedAction;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.model.MemoryTag;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MemoryRepository {

    private final JdbcClient jdbcClient;
    private final MemoryTagRepository tagRepository;
    private final ExtractedActionRepository actionRepository;

    public MemoryRepository(
            JdbcClient jdbcClient,
            MemoryTagRepository tagRepository,
            ExtractedActionRepository actionRepository
    ) {
        this.jdbcClient = jdbcClient;
        this.tagRepository = tagRepository;
        this.actionRepository = actionRepository;
    }

    public UUID insert(MemoryRecord record) {
        jdbcClient.sql("""
                        insert into memory_records (
                            id, user_id, raw_text, normalized_title, summary, type, occurred_at,
                            source, embedding_status, created_at, updated_at
                        )
                        values (
                            :id, :userId, :rawText, :normalizedTitle, :summary, :type, :occurredAt,
                            :source, :embeddingStatus, :createdAt, :updatedAt
                        )
                        """)
                .param("id", record.id())
                .param("userId", record.userId())
                .param("rawText", record.rawText())
                .param("normalizedTitle", record.normalizedTitle())
                .param("summary", record.summary())
                .param("type", record.type().wireValue())
                .param("occurredAt", record.occurredAt())
                .param("source", record.source())
                .param("embeddingStatus", record.embeddingStatus().wireValue())
                .param("createdAt", record.createdAt())
                .param("updatedAt", record.updatedAt())
                .update();
        return record.id();
    }

    public Optional<MemoryDetail> findDetail(UUID userId, UUID recordId) {
        return jdbcClient.sql("""
                        select id, user_id, raw_text, normalized_title, summary, type, occurred_at,
                               source, embedding_status, created_at, updated_at
                        from memory_records
                        where user_id = :userId
                          and id = :recordId
                        """)
                .param("userId", userId)
                .param("recordId", recordId)
                .query(this::mapRecord)
                .optional()
                .map(record -> new MemoryDetail(
                        record,
                        tagRepository.findByMemoryId(userId, recordId),
                        actionRepository.findByMemoryId(userId, recordId)
                ));
    }

    public void updateEmbeddingStatus(UUID userId, UUID recordId, EmbeddingStatus status) {
        jdbcClient.sql("""
                        update memory_records
                        set embedding_status = :embeddingStatus,
                            updated_at = now()
                        where user_id = :userId
                          and id = :recordId
                        """)
                .param("embeddingStatus", status.wireValue())
                .param("userId", userId)
                .param("recordId", recordId)
                .update();
    }

    private MemoryRecord mapRecord(ResultSet resultSet, int rowNumber) throws SQLException {
        return new MemoryRecord(
                resultSet.getObject("id", UUID.class),
                resultSet.getObject("user_id", UUID.class),
                resultSet.getString("raw_text"),
                resultSet.getString("normalized_title"),
                resultSet.getString("summary"),
                MemoryType.fromWireValue(resultSet.getString("type")),
                resultSet.getObject("occurred_at", OffsetDateTime.class),
                resultSet.getString("source"),
                embeddingStatusFromWireValue(resultSet.getString("embedding_status")),
                resultSet.getObject("created_at", OffsetDateTime.class),
                resultSet.getObject("updated_at", OffsetDateTime.class)
        );
    }

    private EmbeddingStatus embeddingStatusFromWireValue(String value) {
        return Arrays.stream(EmbeddingStatus.values())
                .filter(status -> status.wireValue().equals(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown embedding status: " + value));
    }

    public record MemoryDetail(MemoryRecord record, List<MemoryTag> tags, List<ExtractedAction> actions) {
    }
}
