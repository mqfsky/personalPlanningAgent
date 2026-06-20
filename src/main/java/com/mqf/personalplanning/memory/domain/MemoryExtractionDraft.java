package com.mqf.personalplanning.memory.domain;

import java.time.OffsetDateTime;
import java.util.List;

public record MemoryExtractionDraft(
        String title,
        String summary,
        MemoryType type,
        OffsetDateTime occurredAt,
        List<String> tags,
        List<ExtractedActionDraft> actions
) {
}
