package com.mqf.personalplanning.skill;

import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
}
