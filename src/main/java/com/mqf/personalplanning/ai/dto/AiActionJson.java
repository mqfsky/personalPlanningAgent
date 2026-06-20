package com.mqf.personalplanning.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AiActionJson(
        String title,
        @JsonProperty("due_at") String dueAt,
        @JsonProperty("reminder_intent") Boolean reminderIntent
) {
}
