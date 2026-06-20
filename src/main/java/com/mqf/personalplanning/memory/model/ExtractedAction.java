package com.mqf.personalplanning.memory.model;

import com.mqf.personalplanning.memory.domain.ActionStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ExtractedAction(
        UUID id,
        UUID userId,
        UUID memoryRecordId,
        String title,
        OffsetDateTime dueAt,
        boolean reminderIntent,
        ActionStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
