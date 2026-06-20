package com.mqf.personalplanning.memory.repository;

import com.mqf.personalplanning.memory.domain.NormalizedTag;
import com.mqf.personalplanning.memory.model.MemoryTag;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class MemoryTagRepository {

    private final JdbcClient jdbcClient;

    public MemoryTagRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public MemoryTag findOrCreate(UUID userId, NormalizedTag tag, OffsetDateTime now) {
        jdbcClient.sql("""
                        insert into memory_tags (id, user_id, name, normalized_name, created_at)
                        values (:id, :userId, :name, :normalizedName, :createdAt)
                        on conflict (user_id, normalized_name) do nothing
                        """)
                .param("id", UUID.randomUUID())
                .param("userId", userId)
                .param("name", tag.name())
                .param("normalizedName", tag.normalizedName())
                .param("createdAt", now)
                .update();

        return jdbcClient.sql("""
                        select id, user_id, name, normalized_name, created_at
                        from memory_tags
                        where user_id = :userId
                          and normalized_name = :normalizedName
                        """)
                .param("userId", userId)
                .param("normalizedName", tag.normalizedName())
                .query(this::mapTag)
                .single();
    }

    public void link(UUID userId, UUID memoryRecordId, UUID tagId) {
        jdbcClient.sql("""
                        insert into memory_record_tags (memory_record_id, tag_id)
                        select mr.id, mt.id
                        from memory_records mr
                        join memory_tags mt on mt.id = :tagId
                        where mr.id = :memoryRecordId
                          and mr.user_id = :userId
                          and mt.user_id = :userId
                        on conflict do nothing
                        """)
                .param("userId", userId)
                .param("memoryRecordId", memoryRecordId)
                .param("tagId", tagId)
                .update();
    }

    public void deleteLinks(UUID userId, UUID memoryRecordId) {
        jdbcClient.sql("""
                        delete from memory_record_tags mrt
                        using memory_records mr
                        where mrt.memory_record_id = mr.id
                          and mr.user_id = :userId
                          and mr.id = :memoryRecordId
                        """)
                .param("userId", userId)
                .param("memoryRecordId", memoryRecordId)
                .update();
    }

    public List<MemoryTag> findByMemoryId(UUID userId, UUID memoryRecordId) {
        return jdbcClient.sql("""
                        select mt.id, mt.user_id, mt.name, mt.normalized_name, mt.created_at
                        from memory_tags mt
                        join memory_record_tags mrt on mrt.tag_id = mt.id
                        join memory_records mr on mr.id = mrt.memory_record_id
                        where mr.user_id = :userId
                          and mt.user_id = :userId
                          and mr.id = :memoryRecordId
                        order by mt.created_at, mt.name
                        """)
                .param("userId", userId)
                .param("memoryRecordId", memoryRecordId)
                .query(this::mapTag)
                .list();
    }

    public List<MemoryTag> findAll(UUID userId) {
        return jdbcClient.sql("""
                        select id, user_id, name, normalized_name, created_at
                        from memory_tags
                        where user_id = :userId
                        order by normalized_name
                        """)
                .param("userId", userId)
                .query(this::mapTag)
                .list();
    }

    private MemoryTag mapTag(ResultSet resultSet, int rowNumber) throws SQLException {
        return new MemoryTag(
                resultSet.getObject("id", UUID.class),
                resultSet.getObject("user_id", UUID.class),
                resultSet.getString("name"),
                resultSet.getString("normalized_name"),
                resultSet.getObject("created_at", OffsetDateTime.class)
        );
    }
}
