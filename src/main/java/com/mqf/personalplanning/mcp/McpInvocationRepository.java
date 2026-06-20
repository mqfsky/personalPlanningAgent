package com.mqf.personalplanning.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.mqf.personalplanning.common.api.ErrorCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class McpInvocationRepository {

    private static final int MAX_TOOL_NAME_LENGTH = 160;

    private final JdbcClient jdbcClient;

    public McpInvocationRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void log(
            UUID userId,
            String toolName,
            JsonNode input,
            JsonNode output,
            boolean success,
            ErrorCode errorCode,
            String errorMessage
    ) {
        jdbcClient.sql("""
                        insert into mcp_tool_invocations (
                            id, user_id, tool_name, input_json, output_json,
                            success, error_code, error_message
                        )
                        values (
                            :id, :userId, :toolName, cast(:inputJson as jsonb), cast(:outputJson as jsonb),
                            :success, :errorCode, :errorMessage
                        )
                        """)
                .param("id", UUID.randomUUID())
                .param("userId", userId)
                .param("toolName", safeToolName(toolName))
                .param("inputJson", input.toString())
                .param("outputJson", output == null ? null : output.toString())
                .param("success", success)
                .param("errorCode", errorCode == null ? null : errorCode.name())
                .param("errorMessage", errorMessage)
                .update();
    }

    private String safeToolName(String toolName) {
        if (toolName.length() <= MAX_TOOL_NAME_LENGTH) {
            return toolName;
        }
        return toolName.substring(0, MAX_TOOL_NAME_LENGTH);
    }
}
