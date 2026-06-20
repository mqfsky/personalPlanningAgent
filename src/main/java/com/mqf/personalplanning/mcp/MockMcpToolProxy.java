package com.mqf.personalplanning.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class MockMcpToolProxy implements McpToolProxy {

    private static final String SMOKE_ECHO = "smoke.echo";

    private final ObjectMapper objectMapper;

    public MockMcpToolProxy(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public JsonNode invoke(String toolName, JsonNode input) {
        if (!SMOKE_ECHO.equals(toolName)) {
            throw new ApiException(
                    ErrorCode.MCP_INVOCATION_FAILED,
                    HttpStatus.NOT_FOUND,
                    "Unknown MCP tool: " + toolName
            );
        }

        JsonNode message = input == null ? null : input.get("message");
        if (message == null || !message.isTextual() || message.asText().isBlank()) {
            throw new ApiException(
                    ErrorCode.MCP_INVOCATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "message is required"
            );
        }

        return objectMapper.createObjectNode().put("message", message.asText());
    }
}
