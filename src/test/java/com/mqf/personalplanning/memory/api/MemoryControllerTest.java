package com.mqf.personalplanning.memory.api;

import com.jayway.jsonpath.JsonPath;
import com.mqf.personalplanning.ai.AiExtractionService;
import com.mqf.personalplanning.memory.domain.ExtractedActionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(MemoryControllerTest.TestAiConfig.class)
class MemoryControllerTest extends PostgresIntegrationTest {

    private final MockMvc mockMvc;
    private final JdbcClient jdbcClient;

    @Autowired
    MemoryControllerTest(MockMvc mockMvc, JdbcClient jdbcClient) {
        this.mockMvc = mockMvc;
        this.jdbcClient = jdbcClient;
    }

    @Test
    void ingestTimelineDetailPatchAndActionsWork() throws Exception {
        String response = mockMvc.perform(post("/api/memories/ingest")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Read a RAG paper\",\"source\":\"manual\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("learning"))
                .andExpect(jsonPath("$.data.tags[0]").value("RAG"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String id = JsonPath.read(response, "$.data.id");

        mockMvc.perform(get("/api/memories?type=learning&tag=rag")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(id));

        mockMvc.perform(get("/api/memories/" + id)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id));

        mockMvc.perform(patch("/api/memories/" + id)
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Updated title\",\"type\":\"review\",\"summary\":\"Updated summary\",\"tags\":[\"review\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Updated title"))
                .andExpect(jsonPath("$.data.type").value("review"));

        mockMvc.perform(get("/api/actions?status=open")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].title").value("Write paper notes"));
    }

    @Test
    void defaultActionsPrioritizeUndatedOpenActionsBeforeNewerClosedActions() throws Exception {
        mockMvc.perform(post("/api/memories/ingest")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Open undated action\",\"source\":\"manual\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/memories/ingest")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Done undated action\",\"source\":\"manual\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/memories/ingest")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Dated action\",\"source\":\"manual\"}"))
                .andExpect(status().isOk());

        jdbcClient.sql("""
                        update extracted_actions
                        set created_at = case title
                                when 'Older open undated action' then '2026-06-20T08:00:00+08:00'::timestamptz
                                when 'Newer done undated action' then '2026-06-20T09:00:00+08:00'::timestamptz
                                when 'Middle dated action' then '2026-06-20T07:00:00+08:00'::timestamptz
                            end,
                            updated_at = case title
                                when 'Older open undated action' then '2026-06-20T08:00:00+08:00'::timestamptz
                                when 'Newer done undated action' then '2026-06-20T09:00:00+08:00'::timestamptz
                                when 'Middle dated action' then '2026-06-20T07:00:00+08:00'::timestamptz
                            end,
                            status = case title
                                when 'Newer done undated action' then 'done'
                                else status
                            end
                        where title in (
                            'Older open undated action',
                            'Newer done undated action',
                            'Middle dated action'
                        )
                        """)
                .update();

        String response = mockMvc.perform(get("/api/actions")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        List<String> titles = JsonPath.read(response, "$.data.items[*].title");
        List<String> relevantTitles = titles.stream()
                .filter(title -> title.equals("Older open undated action")
                        || title.equals("Middle dated action")
                        || title.equals("Newer done undated action"))
                .toList();

        assertThat(relevantTitles)
                .containsExactly(
                        "Older open undated action",
                        "Middle dated action",
                        "Newer done undated action"
                );
    }

    @Test
    void invalidMemoryTypeParametersReturnValidationErrors() throws Exception {
        mockMvc.perform(get("/api/memories?type=not-a-type")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("Invalid memory type"));

        String response = mockMvc.perform(post("/api/memories/ingest")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Read a RAG paper\",\"source\":\"manual\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String id = JsonPath.read(response, "$.data.id");

        mockMvc.perform(patch("/api/memories/" + id)
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"not-a-type\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("Invalid memory type"));
    }

    @Test
    void patchRejectsOversizedTagsBeforeDatabaseInsert() throws Exception {
        String response = mockMvc.perform(post("/api/memories/ingest")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Read a RAG paper\",\"source\":\"manual\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String id = JsonPath.read(response, "$.data.id");
        String oversizedTag = "a".repeat(81);

        mockMvc.perform(patch("/api/memories/" + id)
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tags\":[\"" + oversizedTag + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("Invalid tag"));
    }

    @TestConfiguration
    static class TestAiConfig {
        @Bean
        AiExtractionService aiExtractionService() {
            return rawText -> {
                if ("Open undated action".equals(rawText)) {
                    return actionDraft("Older open undated action");
                }
                if ("Done undated action".equals(rawText)) {
                    return actionDraft("Newer done undated action");
                }
                if ("Dated action".equals(rawText)) {
                    return new MemoryExtractionDraft(
                            "Middle dated action",
                            "Middle dated action",
                            MemoryType.TASK,
                            OffsetDateTime.parse("2026-06-20T13:00:00+08:00"),
                            List.of("actions"),
                            List.of(new ExtractedActionDraft(
                                    "Middle dated action",
                                    OffsetDateTime.parse("2026-06-21T10:00:00+08:00"),
                                    false
                            ))
                    );
                }
                return new MemoryExtractionDraft(
                        "Review RAG paper",
                        "Read and summarize a RAG paper.",
                        MemoryType.LEARNING,
                        OffsetDateTime.parse("2026-06-20T13:00:00+08:00"),
                        List.of("RAG", "interview"),
                        List.of(new ExtractedActionDraft(
                                "Write paper notes",
                                OffsetDateTime.parse("2026-06-21T10:00:00+08:00"),
                                true
                        ))
                );
            };
        }

        private MemoryExtractionDraft actionDraft(String actionTitle) {
            return new MemoryExtractionDraft(
                    actionTitle,
                    actionTitle,
                    MemoryType.TASK,
                    OffsetDateTime.parse("2026-06-20T13:00:00+08:00"),
                    List.of("actions"),
                    List.of(new ExtractedActionDraft(actionTitle, null, false))
            );
        }
    }
}
