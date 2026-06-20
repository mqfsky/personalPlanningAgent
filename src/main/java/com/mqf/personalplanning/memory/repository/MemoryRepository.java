package com.mqf.personalplanning.memory.repository;

import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.domain.NormalizedTag;
import com.mqf.personalplanning.memory.model.ExtractedAction;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.model.MemoryTag;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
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

    public List<MemoryDetail> search(UUID userId, MemorySearchCriteria criteria) {
        String keywordLike = criteria.keyword() == null ? null : "%" + criteria.keyword() + "%";

        return jdbcClient.sql("""
                        select distinct mr.*
                        from memory_records mr
                        left join memory_record_tags mrt on mrt.memory_record_id = mr.id
                        left join memory_tags mt on mt.id = mrt.tag_id
                        where mr.user_id = :userId
                          and (cast(:from as timestamptz) is null or mr.occurred_at >= cast(:from as timestamptz))
                          and (cast(:to as timestamptz) is null or mr.occurred_at <= cast(:to as timestamptz))
                          and (cast(:type as text) is null or mr.type = cast(:type as text))
                          and (cast(:tag as text) is null or mt.normalized_name = cast(:tag as text))
                          and (cast(:keyword as text) is null or (
                              mr.raw_text ilike :keywordLike
                              or mr.normalized_title ilike :keywordLike
                              or mr.summary ilike :keywordLike
                          ))
                        order by mr.occurred_at desc, mr.created_at desc
                        limit :limit
                        """)
                .param("userId", userId)
                .param("from", criteria.from())
                .param("to", criteria.to())
                .param("type", criteria.type() == null ? null : criteria.type().wireValue())
                .param("tag", criteria.tag())
                .param("keyword", criteria.keyword())
                .param("keywordLike", keywordLike)
                .param("limit", criteria.limit())
                .query(this::mapRecord)
                .list()
                .stream()
                .map(record -> new MemoryDetail(
                        record,
                        tagRepository.findByMemoryId(userId, record.id()),
                        actionRepository.findByMemoryId(userId, record.id())
                ))
                .toList();
    }

    @Transactional
    public Optional<MemoryDetail> patch(UUID userId, UUID recordId, MemoryPatch patch) {
        int updated = jdbcClient.sql("""
                        update memory_records
                        set normalized_title = coalesce(:title, normalized_title),
                            summary = coalesce(:summary, summary),
                            type = coalesce(:type, type),
                            occurred_at = coalesce(:occurredAt, occurred_at),
                            updated_at = now()
                        where id = :recordId
                          and user_id = :userId
                        """)
                .param("title", patch.title())
                .param("summary", patch.summary())
                .param("type", patch.type() == null ? null : patch.type().wireValue())
                .param("occurredAt", patch.occurredAt())
                .param("recordId", recordId)
                .param("userId", userId)
                .update();

        if (updated == 0) {
            return Optional.empty();
        }

        if (patch.tagsPresent()) {
            tagRepository.deleteLinks(userId, recordId);
            OffsetDateTime now = OffsetDateTime.now();
            patch.tags().stream()
                    .map(tag -> tagRepository.findOrCreate(userId, tag, now))
                    .forEach(tag -> tagRepository.link(userId, recordId, tag.id()));
        }

        return findDetail(userId, recordId);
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
                EmbeddingStatus.fromWireValue(resultSet.getString("embedding_status")),
                resultSet.getObject("created_at", OffsetDateTime.class),
                resultSet.getObject("updated_at", OffsetDateTime.class)
        );
    }

    public record MemoryDetail(MemoryRecord record, List<MemoryTag> tags, List<ExtractedAction> actions) {
    }

    public record MemorySearchCriteria(
            OffsetDateTime from,
            OffsetDateTime to,
            MemoryType type,
            String tag,
            String keyword,
            int limit
    ) {
    }

    public record MemoryPatch(
            String title,
            MemoryType type,
            String summary,
            OffsetDateTime occurredAt,
            List<NormalizedTag> tags,
            boolean tagsPresent
    ) {
    }
}
