package com.mqf.personalplanning.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.mqf.personalplanning.ai.dto.AiActionJson;
import com.mqf.personalplanning.ai.dto.AiExtractionJson;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.domain.ExtractedActionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionValidator;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.domain.TagNormalizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;

@Service
public class StructuredAiExtractionService implements AiExtractionService {

    private final ChatCompletionPort chatCompletionPort;
    private final ObjectReader extractionReader;
    private final PromptLoader promptLoader;
    private final MemoryExtractionValidator validator;
    private final Clock clock;

    @Autowired
    public StructuredAiExtractionService(
            ChatCompletionPort chatCompletionPort,
            ObjectMapper objectMapper,
            PromptLoader promptLoader,
            Clock clock,
            @Value("${app.ai.extraction.max-tags:8}") int maxTags,
            @Value("${app.ai.extraction.max-actions:5}") int maxActions
    ) {
        this(
                chatCompletionPort,
                objectMapper,
                promptLoader,
                new MemoryExtractionValidator(new TagNormalizer(maxTags), maxActions),
                clock
        );
    }

    public StructuredAiExtractionService(
            ChatCompletionPort chatCompletionPort,
            ObjectMapper objectMapper,
            PromptLoader promptLoader,
            MemoryExtractionValidator validator,
            Clock clock
    ) {
        this.chatCompletionPort = Objects.requireNonNull(chatCompletionPort, "chatCompletionPort");
        this.extractionReader = strictExtractionReader(objectMapper);
        this.promptLoader = Objects.requireNonNull(promptLoader, "promptLoader");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public MemoryExtractionDraft extract(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "text must not be blank"
            );
        }
        String modelOutput = complete(buildUserPrompt(rawText));
        AiExtractionJson extractionJson = parseModelOutput(modelOutput);
        return validator.validate(toDraft(extractionJson));
    }

    private ObjectReader strictExtractionReader(ObjectMapper objectMapper) {
        ObjectMapper aiObjectMapper = Objects.requireNonNull(objectMapper, "objectMapper")
                .copy()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
                .configure(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, true)
                .configure(DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT, false)
                .configure(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT, false);
        return aiObjectMapper.readerFor(AiExtractionJson.class);
    }

    private String complete(String userPrompt) {
        try {
            return chatCompletionPort.complete(promptLoader.systemPrompt(), userPrompt);
        } catch (RuntimeException exception) {
            throw new ApiException(
                    ErrorCode.AI_EXTRACTION_FAILED,
                    HttpStatus.BAD_GATEWAY,
                    "AI extraction model call failed"
            );
        }
    }

    private String buildUserPrompt(String rawText) {
        return """
            Current server time: %s

            Raw note:
            %s
            """.formatted(OffsetDateTime.now(clock), rawText == null ? "" : rawText);
    }

    private AiExtractionJson parseModelOutput(String modelOutput) {
        if (modelOutput == null) {
            throw parseFailed();
        }
        try {
            AiExtractionJson extractionJson = extractionReader.readValue(modelOutput);
            if (extractionJson == null) {
                throw new ApiException(
                        ErrorCode.INVALID_AI_OUTPUT,
                        HttpStatus.BAD_REQUEST,
                        "AI output must be a JSON object"
                );
            }
            return extractionJson;
        } catch (UnrecognizedPropertyException exception) {
            throw invalidOutput("AI output contains unknown field: " + exception.getPropertyName());
        } catch (JsonMappingException exception) {
            throw invalidOutput("Invalid AI output schema");
        } catch (JsonProcessingException exception) {
            throw parseFailed();
        }
    }

    private MemoryExtractionDraft toDraft(AiExtractionJson extractionJson) {
        return new MemoryExtractionDraft(
                extractionJson.title(),
                extractionJson.summary(),
                MemoryType.fromWireValue(extractionJson.type()),
                parseRequiredDateTime(extractionJson.occurredAt(), "occurred_at"),
                extractionJson.tags() == null ? List.of() : extractionJson.tags(),
                toActions(extractionJson.actions())
        );
    }

    private List<ExtractedActionDraft> toActions(List<AiActionJson> actionJsons) {
        if (actionJsons == null) {
            return List.of();
        }
        return actionJsons.stream()
                .filter(Objects::nonNull)
                .map(this::toAction)
                .toList();
    }

    private ExtractedActionDraft toAction(AiActionJson actionJson) {
        if (actionJson.reminderIntent() == null) {
            throw invalidOutput("actions.reminder_intent is required");
        }
        return new ExtractedActionDraft(
                actionJson.title(),
                parseOptionalDateTime(actionJson.dueAt(), "actions.due_at"),
                actionJson.reminderIntent()
        );
    }

    private OffsetDateTime parseRequiredDateTime(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw invalidOutput(fieldName + " is required");
        }
        return parseDateTime(value, fieldName);
    }

    private OffsetDateTime parseOptionalDateTime(String value, String fieldName) {
        if (value == null) {
            return null;
        }
        return parseDateTime(value, fieldName);
    }

    private OffsetDateTime parseDateTime(String value, String fieldName) {
        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException exception) {
            throw invalidOutput("Invalid " + fieldName + "; expected ISO-8601 offset date-time");
        }
    }

    private ApiException parseFailed() {
        return new ApiException(
                ErrorCode.AI_EXTRACTION_FAILED,
                HttpStatus.BAD_GATEWAY,
                "Failed to parse AI extraction response"
        );
    }

    private ApiException invalidOutput(String message) {
        return new ApiException(ErrorCode.INVALID_AI_OUTPUT, HttpStatus.BAD_REQUEST, message);
    }
}
