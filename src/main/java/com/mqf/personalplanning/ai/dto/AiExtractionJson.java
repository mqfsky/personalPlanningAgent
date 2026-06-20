package com.mqf.personalplanning.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record AiExtractionJson(
        String title,
        String summary,
        String type,
        @JsonProperty("occurred_at") String occurredAt,
        List<String> tags,
        List<AiActionJson> actions
) {
}
