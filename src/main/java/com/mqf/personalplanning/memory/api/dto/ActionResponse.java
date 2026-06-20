package com.mqf.personalplanning.memory.api.dto;

import com.mqf.personalplanning.memory.model.ExtractedAction;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ActionResponse(
        UUID id,
        UUID memoryRecordId,
        String title,
        OffsetDateTime dueAt,
        boolean reminderIntent,
        String status
) {

    public static ActionResponse from(ExtractedAction action) {
        return new ActionResponse(
                action.id(),
                action.memoryRecordId(),
                action.title(),
                action.dueAt(),
                action.reminderIntent(),
                action.status().wireValue()
        );
    }
}
