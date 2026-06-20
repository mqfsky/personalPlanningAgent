package com.mqf.personalplanning.memory.model;

import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.MemoryType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MemoryRecord(
        UUID id,
        UUID userId,
        String rawText,
        String normalizedTitle,
        String summary,
        MemoryType type,
        OffsetDateTime occurredAt,
        String source,
        EmbeddingStatus embeddingStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
