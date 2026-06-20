package com.mqf.personalplanning.memory.repository;

import com.mqf.personalplanning.memory.domain.ActionStatus;
import com.mqf.personalplanning.memory.model.ExtractedAction;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class ExtractedActionRepository {

    private final JdbcClient jdbcClient;

    public ExtractedActionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void insert(ExtractedAction action) {
        jdbcClient.sql("""
                        insert into extracted_actions (
                            id, user_id, memory_record_id, title, due_at, reminder_intent,
                            status, created_at, updated_at
                        )
                        values (
                            :id, :userId, :memoryRecordId, :title, :dueAt, :reminderIntent,
                            :status, :createdAt, :updatedAt
                        )
                        """)
                .param("id", action.id())
                .param("userId", action.userId())
                .param("memoryRecordId", action.memoryRecordId())
                .param("title", action.title())
                .param("dueAt", action.dueAt())
                .param("reminderIntent", action.reminderIntent())
                .param("status", action.status().wireValue())
                .param("createdAt", action.createdAt())
                .param("updatedAt", action.updatedAt())
                .update();
    }

    public List<ExtractedAction> findByMemoryId(UUID userId, UUID memoryRecordId) {
        return jdbcClient.sql("""
                        select id, user_id, memory_record_id, title, due_at, reminder_intent,
                               status, created_at, updated_at
                        from extracted_actions
                        where user_id = :userId
                          and memory_record_id = :memoryRecordId
                        order by created_at, id
                        """)
                .param("userId", userId)
                .param("memoryRecordId", memoryRecordId)
                .query(this::mapAction)
                .list();
    }

    public List<ExtractedAction> search(UUID userId, ActionSearchCriteria criteria) {
        return jdbcClient.sql("""
                        select id, user_id, memory_record_id, title, due_at, reminder_intent,
                               status, created_at, updated_at
                        from extracted_actions
                        where user_id = :userId
                          and (cast(:status as text) is null or status = cast(:status as text))
                          and (cast(:dueFrom as timestamptz) is null or due_at >= cast(:dueFrom as timestamptz))
                          and (cast(:dueTo as timestamptz) is null or due_at <= cast(:dueTo as timestamptz))
                          and (cast(:memoryId as uuid) is null or memory_record_id = cast(:memoryId as uuid))
                        order by
                          case
                              when cast(:status as text) is null and due_at is null and status = 'open' then 0
                              when due_at is not null then 1
                              else 2
                          end,
                          case
                              when cast(:status as text) is null and due_at is null and status = 'open' then created_at
                          end desc,
                          due_at asc,
                          created_at desc,
                          id
                        limit :limit
                        """)
                .param("userId", userId)
                .param("status", criteria.status() == null ? null : criteria.status().wireValue())
                .param("dueFrom", criteria.dueFrom())
                .param("dueTo", criteria.dueTo())
                .param("memoryId", criteria.memoryId())
                .param("limit", criteria.limit())
                .query(this::mapAction)
                .list();
    }

    private ExtractedAction mapAction(ResultSet resultSet, int rowNumber) throws SQLException {
        return new ExtractedAction(
                resultSet.getObject("id", UUID.class),
                resultSet.getObject("user_id", UUID.class),
                resultSet.getObject("memory_record_id", UUID.class),
                resultSet.getString("title"),
                resultSet.getObject("due_at", OffsetDateTime.class),
                resultSet.getBoolean("reminder_intent"),
                ActionStatus.fromWireValue(resultSet.getString("status")),
                resultSet.getObject("created_at", OffsetDateTime.class),
                resultSet.getObject("updated_at", OffsetDateTime.class)
        );
    }

    public record ActionSearchCriteria(
            ActionStatus status,
            OffsetDateTime dueFrom,
            OffsetDateTime dueTo,
            UUID memoryId,
            int limit
    ) {
    }
}
