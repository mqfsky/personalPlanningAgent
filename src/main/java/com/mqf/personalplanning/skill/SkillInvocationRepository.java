package com.mqf.personalplanning.skill;

import com.fasterxml.jackson.databind.JsonNode;
import com.mqf.personalplanning.common.api.ErrorCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class SkillInvocationRepository {

    private final JdbcClient jdbcClient;

    public SkillInvocationRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void log(
            UUID userId,
            String skillName,
            JsonNode input,
            JsonNode output,
            boolean success,
            ErrorCode errorCode,
            String errorMessage
    ) {
        jdbcClient.sql("""
                        insert into skill_invocations (
                            id, user_id, skill_name, input_json, output_json,
                            success, error_code, error_message
                        )
                        values (
                            :id, :userId, :skillName, cast(:inputJson as jsonb), cast(:outputJson as jsonb),
                            :success, :errorCode, :errorMessage
                        )
                        """)
                .param("id", UUID.randomUUID())
                .param("userId", userId)
                .param("skillName", skillName)
                .param("inputJson", input.toString())
                .param("outputJson", output == null ? null : output.toString())
                .param("success", success)
                .param("errorCode", errorCode == null ? null : errorCode.name())
                .param("errorMessage", errorMessage)
                .update();
    }
}
