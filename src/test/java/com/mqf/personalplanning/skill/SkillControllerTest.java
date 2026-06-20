package com.mqf.personalplanning.skill;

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

@Import(SkillControllerTest.ThrowingLogConfig.class)
class SkillControllerTest extends PostgresIntegrationTest {

    private final MockMvc mockMvc;
    private final JdbcClient jdbcClient;

    @Autowired
    SkillControllerTest(MockMvc mockMvc, JdbcClient jdbcClient) {
        this.mockMvc = mockMvc;
        this.jdbcClient = jdbcClient;
    }

    @Test
    void listsAndInvokesExampleSkill() throws Exception {
        int initialSuccessCount = invocationCount("echo", true);

        mockMvc.perform(get("/api/skills").with(user("admin").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].name").value("echo"));

        mockMvc.perform(post("/api/skills/echo/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.output.message").value("hello"));

        assertThat(invocationCount("echo", true)).isEqualTo(initialSuccessCount + 1);
        assertThat(latestInvocationOutput("echo")).contains("\"message\": \"hello\"");
    }

    @Test
    void invalidInputReturnsSkillFailureAndLogsFailure() throws Exception {
        int initialFailureCount = invocationCount("echo", false);

        mockMvc.perform(post("/api/skills/echo/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("SKILL_INVOCATION_FAILED"))
            .andExpect(jsonPath("$.error.message").value("message is required"));

        assertThat(invocationCount("echo", false)).isEqualTo(initialFailureCount + 1);
        assertThat(latestInvocationErrorCode("echo")).isEqualTo("SKILL_INVOCATION_FAILED");
    }

    @Test
    void unknownSkillReturnsNotFoundAndLogsFailure() throws Exception {
        int initialFailureCount = invocationCount("missing", false);

        mockMvc.perform(post("/api/skills/missing/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error.code").value("NOT_FOUND"))
            .andExpect(jsonPath("$.error.message").value("Skill not found: missing"));

        assertThat(invocationCount("missing", false)).isEqualTo(initialFailureCount + 1);
        assertThat(latestInvocationErrorCode("missing")).isEqualTo("NOT_FOUND");
    }

    @Test
    void successLogFailureDoesNotChangeSkillResponse() throws Exception {
        mockMvc.perform(post("/api/skills/echo/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\",\"simulateLogFailure\":true}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.output.message").value("hello"));
    }

    @Test
    void failureLogFailureDoesNotMaskOriginalSkillError() throws Exception {
        mockMvc.perform(post("/api/skills/echo/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"   \",\"simulateLogFailure\":true}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("SKILL_INVOCATION_FAILED"))
            .andExpect(jsonPath("$.error.message").value("message is required"));
    }

    @Test
    void oversizedUnknownSkillNameStillReturnsNotFound() throws Exception {
        String skillName = "missing-" + "x".repeat(140);

        mockMvc.perform(post("/api/skills/" + skillName + "/invoke")
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error.code").value("NOT_FOUND"))
            .andExpect(jsonPath("$.error.message").value("Skill not found: " + skillName));
    }

    private int invocationCount(String skillName, boolean success) {
        return jdbcClient.sql("""
                    select count(*)
                    from skill_invocations
                    where skill_name = :skillName
                      and success = :success
                    """)
                .param("skillName", skillName)
                .param("success", success)
                .query(Integer.class)
                .single();
    }

    private String latestInvocationOutput(String skillName) {
        return jdbcClient.sql("""
                    select output_json::text
                    from skill_invocations
                    where skill_name = :skillName
                    order by created_at desc
                    limit 1
                    """)
                .param("skillName", skillName)
                .query(String.class)
                .single();
    }

    private String latestInvocationErrorCode(String skillName) {
        return jdbcClient.sql("""
                    select error_code
                    from skill_invocations
                    where skill_name = :skillName
                    order by created_at desc
                    limit 1
                    """)
                .param("skillName", skillName)
                .query(String.class)
                .single();
    }

    @TestConfiguration
    static class ThrowingLogConfig {

        @Bean
        @Primary
        SkillInvocationRepository skillInvocationRepository(JdbcClient jdbcClient) {
            return new ThrowingSkillInvocationRepository(jdbcClient);
        }
    }

    static class ThrowingSkillInvocationRepository extends SkillInvocationRepository {

        ThrowingSkillInvocationRepository(JdbcClient jdbcClient) {
            super(jdbcClient);
        }

        @Override
        public void log(
                UUID userId,
                String skillName,
                JsonNode input,
                JsonNode output,
                boolean success,
                ErrorCode errorCode,
                String errorMessage
        ) {
            if (input.has("simulateLogFailure") && input.get("simulateLogFailure").asBoolean()) {
                throw new IllegalStateException("simulated audit write failure");
            }
            super.log(userId, skillName, input, output, success, errorCode, errorMessage);
        }
    }
}
