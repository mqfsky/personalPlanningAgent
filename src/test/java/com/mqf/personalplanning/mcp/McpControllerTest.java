package com.mqf.personalplanning.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(McpControllerTest.ThrowingLogConfig.class)
class McpControllerTest extends PostgresIntegrationTest {

    private final MockMvc mockMvc;
    private final JdbcClient jdbcClient;

    @Autowired
    McpControllerTest(MockMvc mockMvc, JdbcClient jdbcClient) {
        this.mockMvc = mockMvc;
        this.jdbcClient = jdbcClient;
    }

    @Test
    void returnsConfiguredServerAndInvokesSmokeTool() throws Exception {
        int initialSuccessCount = invocationCount("smoke.echo", true);

        mockMvc.perform(get("/api/mcp/servers").with(user("admin").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].name").value("mock-local"));

        mockMvc.perform(post("/api/mcp/tools/smoke.echo/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello mcp\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.output.message").value("hello mcp"));

        assertThat(invocationCount("smoke.echo", true)).isEqualTo(initialSuccessCount + 1);
        assertThat(latestInvocationOutput("smoke.echo")).contains("\"message\": \"hello mcp\"");
    }

    @Test
    void invalidInputReturnsMcpFailureAndLogsFailure() throws Exception {
        int initialFailureCount = invocationCount("smoke.echo", false);

        mockMvc.perform(post("/api/mcp/tools/smoke.echo/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("MCP_INVOCATION_FAILED"))
            .andExpect(jsonPath("$.error.message").value("message is required"));

        assertThat(invocationCount("smoke.echo", false)).isEqualTo(initialFailureCount + 1);
        assertThat(latestInvocationErrorCode("smoke.echo")).isEqualTo("MCP_INVOCATION_FAILED");
    }

    @Test
    void oversizedUnknownToolNameReturnsMcpNotFoundAndLogsSafely() throws Exception {
        String toolName = "missing." + "x".repeat(180);

        mockMvc.perform(post("/api/mcp/tools/" + toolName + "/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error.code").value("MCP_INVOCATION_FAILED"))
            .andExpect(jsonPath("$.error.message").value("Unknown MCP tool: " + toolName));

        assertThat(latestInvocationErrorCode(toolName.substring(0, 160))).isEqualTo("MCP_INVOCATION_FAILED");
    }

    @Test
    void successLogFailureDoesNotChangeToolResponse() throws Exception {
        mockMvc.perform(post("/api/mcp/tools/smoke.echo/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\",\"simulateLogFailure\":true}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.output.message").value("hello"));
    }

    @Test
    void failureLogFailureDoesNotMaskOriginalToolError() throws Exception {
        mockMvc.perform(post("/api/mcp/tools/smoke.echo/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"   \",\"simulateLogFailure\":true}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("MCP_INVOCATION_FAILED"))
            .andExpect(jsonPath("$.error.message").value("message is required"));
    }

    private int invocationCount(String toolName, boolean success) {
        return jdbcClient.sql("""
                    select count(*)
                    from mcp_tool_invocations
                    where tool_name = :toolName
                      and success = :success
                    """)
                .param("toolName", toolName)
                .param("success", success)
                .query(Integer.class)
                .single();
    }

    private String latestInvocationOutput(String toolName) {
        return jdbcClient.sql("""
                    select output_json::text
                    from mcp_tool_invocations
                    where tool_name = :toolName
                    order by created_at desc
                    limit 1
                    """)
                .param("toolName", toolName)
                .query(String.class)
                .single();
    }

    private String latestInvocationErrorCode(String toolName) {
        return jdbcClient.sql("""
                    select error_code
                    from mcp_tool_invocations
                    where tool_name = :toolName
                    order by created_at desc
                    limit 1
                    """)
                .param("toolName", toolName)
                .query(String.class)
                .single();
    }

    @TestConfiguration
    static class ThrowingLogConfig {

        @Bean
        @Primary
        McpInvocationRepository mcpInvocationRepository(JdbcClient jdbcClient) {
            return new ThrowingMcpInvocationRepository(jdbcClient);
        }
    }

    static class ThrowingMcpInvocationRepository extends McpInvocationRepository {

        ThrowingMcpInvocationRepository(JdbcClient jdbcClient) {
            super(jdbcClient);
        }

        @Override
        public void log(
                UUID userId,
                String toolName,
                JsonNode input,
                JsonNode output,
                boolean success,
                ErrorCode errorCode,
                String errorMessage
        ) {
            if (input.has("simulateLogFailure") && input.get("simulateLogFailure").asBoolean()) {
                throw new IllegalStateException("simulated audit write failure");
            }
            super.log(userId, toolName, input, output, success, errorCode, errorMessage);
        }
    }
}
