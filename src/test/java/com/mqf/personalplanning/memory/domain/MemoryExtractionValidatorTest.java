package com.mqf.personalplanning.memory.domain;

import com.mqf.personalplanning.common.api.ApiException;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemoryExtractionValidatorTest {

    private final MemoryExtractionValidator validator = new MemoryExtractionValidator(
            new TagNormalizer(5),
            3
    );

    @Test
    void acceptsValidExtraction() {
        OffsetDateTime occurredAt = OffsetDateTime.parse("2026-06-20T09:30:00+08:00");
        OffsetDateTime dueAt = OffsetDateTime.parse("2026-06-21T10:00:00+08:00");
        ExtractedActionDraft action = new ExtractedActionDraft("Review interview notes", dueAt, true);
        MemoryExtractionDraft draft = new MemoryExtractionDraft(
                "RAG interview prep",
                "Practiced retrieval augmented generation interview questions.",
                MemoryType.LEARNING,
                occurredAt,
                List.of(" RAG ", "interview"),
                List.of(action)
        );

        MemoryExtractionDraft validated = validator.validate(draft);

        assertThat(validated.type()).isEqualTo(MemoryType.LEARNING);
        assertThat(validated.tags()).containsExactly("RAG", "interview");
        assertThat(validated.actions()).containsExactly(action);
    }

    @Test
    void rejectsBlankTitle() {
        MemoryExtractionDraft draft = new MemoryExtractionDraft(
                " ",
                "Summary",
                MemoryType.LEARNING,
                OffsetDateTime.parse("2026-06-20T09:30:00+08:00"),
                List.of("rag"),
                List.of()
        );

        assertThatThrownBy(() -> validator.validate(draft))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("title");
    }
}
