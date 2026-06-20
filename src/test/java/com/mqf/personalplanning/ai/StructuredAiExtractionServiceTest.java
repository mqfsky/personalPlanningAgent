package com.mqf.personalplanning.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionValidator;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.domain.TagNormalizer;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StructuredAiExtractionServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-06-20T05:00:00Z"), ZoneOffset.UTC);
    private final MemoryExtractionValidator validator = new MemoryExtractionValidator(new TagNormalizer(8), 5);

    @Test
    void parsesStrictValidJson() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> """
            {
              "title": "Review RAG paper",
              "summary": "Read and summarize a RAG paper.",
              "type": "learning",
              "occurred_at": "2026-06-20T13:00:00+08:00",
              "tags": ["RAG", "interview"],
              "actions": [
                {
                  "title": "Write paper notes",
                  "due_at": "2026-06-21T10:00:00+08:00",
                  "reminder_intent": true
                }
              ]
            }
            """;

        StructuredAiExtractionService service = new StructuredAiExtractionService(
            port,
            new ObjectMapper().findAndRegisterModules(),
            new PromptLoader("test prompt"),
            validator,
            clock
        );

        MemoryExtractionDraft draft = service.extract("Read a RAG paper and remind me to write notes tomorrow.");

        assertThat(draft.title()).isEqualTo("Review RAG paper");
        assertThat(draft.type()).isEqualTo(MemoryType.LEARNING);
        assertThat(draft.tags()).containsExactly("RAG", "interview");
        assertThat(draft.actions()).hasSize(1);
    }

    @Test
    void malformedJsonRaisesRetryableApiException() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> "{not-json";
        StructuredAiExtractionService service = new StructuredAiExtractionService(
            port,
            new ObjectMapper().findAndRegisterModules(),
            new PromptLoader("test prompt"),
            validator,
            clock
        );

        assertThatThrownBy(() -> service.extract("bad model output"))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("parse");
    }

    @Test
    void invalidMemoryTypeIsRejected() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> """
            {"title":"x","summary":"y","type":"calendar","occurred_at":"2026-06-20T13:00:00+08:00","tags":[],"actions":[]}
            """;
        StructuredAiExtractionService service = new StructuredAiExtractionService(
            port,
            new ObjectMapper().findAndRegisterModules(),
            new PromptLoader("test prompt"),
            validator,
            clock
        );

        assertThatThrownBy(() -> service.extract("invalid type"))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("Invalid memory type");
    }
}
