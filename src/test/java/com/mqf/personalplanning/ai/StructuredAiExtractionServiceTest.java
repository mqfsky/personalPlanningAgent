package com.mqf.personalplanning.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionValidator;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.domain.TagNormalizer;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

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

        assertApiExceptionThrownBy(
                () -> newService(port).extract("bad model output"),
                ErrorCode.AI_EXTRACTION_FAILED,
                HttpStatus.BAD_GATEWAY,
                "parse"
        );
    }

    @Test
    void modelCallFailureRaisesRetryableApiException() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> {
            throw new IllegalStateException("connection refused");
        };

        assertApiExceptionThrownBy(
                () -> newService(port).extract("model unavailable"),
                ErrorCode.AI_EXTRACTION_FAILED,
                HttpStatus.BAD_GATEWAY,
                "model call failed"
        );
    }

    @Test
    void invalidMemoryTypeIsRejected() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> """
            {"title":"x","summary":"y","type":"calendar","occurred_at":"2026-06-20T13:00:00+08:00","tags":[],"actions":[]}
            """;

        assertApiExceptionThrownBy(
                () -> newService(port).extract("invalid type"),
                ErrorCode.INVALID_AI_OUTPUT,
                HttpStatus.BAD_REQUEST,
                "Invalid memory type"
        );
    }

    @Test
    void missingReminderIntentIsRejected() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> """
            {
              "title": "Review RAG paper",
              "summary": "Read and summarize a RAG paper.",
              "type": "learning",
              "occurred_at": "2026-06-20T13:00:00+08:00",
              "tags": [],
              "actions": [
                {
                  "title": "Write paper notes",
                  "due_at": "2026-06-21T10:00:00+08:00"
                }
              ]
            }
            """;

        assertApiExceptionThrownBy(
                () -> newService(port).extract("missing reminder flag"),
                ErrorCode.INVALID_AI_OUTPUT,
                HttpStatus.BAD_REQUEST,
                "reminder_intent"
        );
    }

    @Test
    void blankTextIsRejectedBeforeCallingModel() {
        AtomicBoolean called = new AtomicBoolean(false);
        ChatCompletionPort port = (systemPrompt, userPrompt) -> {
            called.set(true);
            return validJson();
        };

        assertApiExceptionThrownBy(
                () -> newService(port).extract("  "),
                ErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                "text must not be blank"
        );
        assertThat(called).isFalse();
    }

    @Test
    void unknownFieldsAreRejectedByStrictParser() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> """
            {
              "title": "Review RAG paper",
              "summary": "Read and summarize a RAG paper.",
              "type": "learning",
              "occurred_at": "2026-06-20T13:00:00+08:00",
              "tags": [],
              "actions": [],
              "extra": "not allowed"
            }
            """;

        assertApiExceptionThrownBy(
                () -> newService(port).extract("strict parser"),
                ErrorCode.INVALID_AI_OUTPUT,
                HttpStatus.BAD_REQUEST,
                "unknown field"
        );
    }

    @Test
    void invalidOccurredAtUsesGenericApiMessage() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> """
            {
              "title": "Review RAG paper",
              "summary": "Read and summarize a RAG paper.",
              "type": "learning",
              "occurred_at": "definitely-not-a-date",
              "tags": [],
              "actions": []
            }
            """;

        ApiException exception = assertApiExceptionThrownBy(
                () -> newService(port).extract("bad date"),
                ErrorCode.INVALID_AI_OUTPUT,
                HttpStatus.BAD_REQUEST,
                "Invalid occurred_at; expected ISO-8601 offset date-time"
        );
        assertThat(exception).hasMessageNotContaining("definitely-not-a-date");
    }

    @Test
    void invalidActionDueAtUsesGenericApiMessage() {
        ChatCompletionPort port = (systemPrompt, userPrompt) -> """
            {
              "title": "Review RAG paper",
              "summary": "Read and summarize a RAG paper.",
              "type": "learning",
              "occurred_at": "2026-06-20T13:00:00+08:00",
              "tags": [],
              "actions": [
                {
                  "title": "Write paper notes",
                  "due_at": "private bad date value",
                  "reminder_intent": true
                }
              ]
            }
            """;

        ApiException exception = assertApiExceptionThrownBy(
                () -> newService(port).extract("bad action date"),
                ErrorCode.INVALID_AI_OUTPUT,
                HttpStatus.BAD_REQUEST,
                "Invalid actions.due_at; expected ISO-8601 offset date-time"
        );
        assertThat(exception).hasMessageNotContaining("private bad date value");
    }

    @Test
    void promptContainsSystemPromptRawNoteAndServerTime() {
        AtomicReference<String> capturedSystemPrompt = new AtomicReference<>();
        AtomicReference<String> capturedUserPrompt = new AtomicReference<>();
        ChatCompletionPort port = (systemPrompt, userPrompt) -> {
            capturedSystemPrompt.set(systemPrompt);
            capturedUserPrompt.set(userPrompt);
            return validJson();
        };

        newService(port, "literal prompt").extract("Read a RAG paper tomorrow.");

        assertThat(capturedSystemPrompt.get()).isEqualTo("literal prompt");
        assertThat(capturedUserPrompt.get()).contains("Read a RAG paper tomorrow.");
        assertThat(capturedUserPrompt.get()).contains("2026-06-20T05:00Z");
    }

    private StructuredAiExtractionService newService(ChatCompletionPort port) {
        return newService(port, "test prompt");
    }

    private StructuredAiExtractionService newService(ChatCompletionPort port, String systemPrompt) {
        return new StructuredAiExtractionService(
                port,
                new ObjectMapper().findAndRegisterModules(),
                new PromptLoader(systemPrompt),
                validator,
                clock
        );
    }

    private String validJson() {
        return """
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
    }

    private ApiException assertApiExceptionThrownBy(
            ThrowingCallable callable,
            ErrorCode errorCode,
            HttpStatus status,
            String message
    ) {
        AtomicReference<ApiException> captured = new AtomicReference<>();
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(errorCode);
                    assertThat(exception.status()).isEqualTo(status);
                    assertThat(exception).hasMessageContaining(message);
                    captured.set(exception);
                });
        return captured.get();
    }
}
