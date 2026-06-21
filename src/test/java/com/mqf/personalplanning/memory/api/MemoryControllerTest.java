package com.mqf.personalplanning.memory.api;

import com.jayway.jsonpath.JsonPath;
import com.mqf.personalplanning.ai.AiExtractionService;
import com.mqf.personalplanning.ai.EmbeddingPort;
import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.auth.UserRole;
import com.mqf.personalplanning.memory.domain.ExtractedActionDraft;
import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.repository.MemoryEmbeddingRepository;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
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
import java.util.UUID;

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
    private final UserRepository userRepository;
    private final MemoryRepository memoryRepository;
    private final MemoryEmbeddingRepository embeddingRepository;

    @Autowired
    MemoryControllerTest(
            MockMvc mockMvc,
            JdbcClient jdbcClient,
            UserRepository userRepository,
            MemoryRepository memoryRepository,
            MemoryEmbeddingRepository embeddingRepository
    ) {
        this.mockMvc = mockMvc;
        this.jdbcClient = jdbcClient;
        this.userRepository = userRepository;
        this.memoryRepository = memoryRepository;
        this.embeddingRepository = embeddingRepository;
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

    @Test
    void semanticSearchReturnsCurrentUserMemoriesWithScoresTagsAndActions() throws Exception {
        String response = mockMvc.perform(post("/api/memories/ingest")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Read a RAG paper\",\"source\":\"manual\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = JsonPath.read(response, "$.data.id");
        UUID memoryId = UUID.fromString(id);
        markEmbeddingCompleted(memoryId);
        embeddingRepository.insert(adminUser().id(), memoryId, vector(1.0f, 0.0f), "model-a", occurredAt());

        AppUser otherUser = insertUser("semantic-other");
        UUID otherMemoryId = insertMemory(otherUser.id(), "Other user exact match", occurredAt());
        embeddingRepository.insert(otherUser.id(), otherMemoryId, vector(1.0f, 0.0f), "model-a", occurredAt());

        String searchResponse = mockMvc.perform(get("/api/memories/semantic-search")
                        .with(user("admin").roles("ADMIN"))
                        .param("query", "RAG interview recap")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].id").value(id))
                .andExpect(jsonPath("$.data.items[0].title").value("Review RAG paper"))
                .andExpect(jsonPath("$.data.items[0].actions[0].title").value("Write paper notes"))
                .andExpect(jsonPath("$.data.items[0].similarity").value(1.0))
                .andExpect(jsonPath("$.data.items[0].distance").value(0.0))
                .andReturn()
                .getResponse()
                .getContentAsString();

        List<String> ids = JsonPath.read(searchResponse, "$.data.items[*].id");
        assertThat(ids).doesNotContain(otherMemoryId.toString());
        List<String> tags = JsonPath.read(searchResponse, "$.data.items[0].tags[*]");
        assertThat(tags).contains("RAG");
    }

    @Test
    void semanticSearchRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/memories/semantic-search")
                        .param("query", "RAG interview recap"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void semanticSearchRejectsBlankQuery() throws Exception {
        mockMvc.perform(get("/api/memories/semantic-search")
                        .with(user("admin").roles("ADMIN"))
                        .param("query", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("query must not be blank"));
    }

    @Test
    void semanticSearchReturnsStableErrorWhenEmbeddingProviderFails() throws Exception {
        mockMvc.perform(get("/api/memories/semantic-search")
                        .with(user("admin").roles("ADMIN"))
                        .param("query", "fail embedding"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("EMBEDDING_FAILED"))
                .andExpect(jsonPath("$.error.message").value("Query embedding failed"));
    }

    private AppUser adminUser() {
        return userRepository.findByUsername("admin").orElseThrow();
    }

    private void markEmbeddingCompleted(UUID memoryId) {
        jdbcClient.sql("""
                        update memory_records
                        set embedding_status = 'completed'
                        where id = :memoryId
                        """)
                .param("memoryId", memoryId)
                .update();
    }

    private AppUser insertUser(String usernamePrefix) {
        OffsetDateTime now = occurredAt();
        AppUser user = new AppUser(
                UUID.randomUUID(),
                usernamePrefix + "-" + UUID.randomUUID(),
                "{noop}pw",
                UserRole.ADMIN,
                true,
                now,
                now
        );
        userRepository.insert(user);
        return user;
    }

    private UUID insertMemory(UUID userId, String title, OffsetDateTime now) {
        UUID recordId = UUID.randomUUID();
        memoryRepository.insert(new MemoryRecord(
                recordId,
                userId,
                title,
                title,
                "summary for " + title,
                MemoryType.OTHER,
                now,
                "manual",
                EmbeddingStatus.COMPLETED,
                now,
                now
        ));
        return recordId;
    }

    private static OffsetDateTime occurredAt() {
        return OffsetDateTime.parse("2026-06-20T13:00:00+08:00");
    }

    private static float[] vector(float first, float second) {
        float[] vector = new float[1536];
        vector[0] = first;
        vector[1] = second;
        return vector;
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

        @Bean
        EmbeddingPort embeddingPort() {
            return text -> {
                if ("fail embedding".equals(text)) {
                    throw new IllegalStateException("embedding provider unavailable");
                }
                return vector(1.0f, 0.0f);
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
