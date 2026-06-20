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
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(MemoryControllerTest.TestAiConfig.class)
class MemoryControllerTest extends PostgresIntegrationTest {

    private final MockMvc mockMvc;

    @Autowired
    MemoryControllerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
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

    @TestConfiguration
    static class TestAiConfig {
        @Bean
        AiExtractionService aiExtractionService() {
            return rawText -> new MemoryExtractionDraft(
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
        }
    }
}
