package com.mqf.personalplanning.memory.api.dto;

import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

public record PatchMemoryRequest(
        @Size(max = 180) String title,
        String type,
        String summary,
        OffsetDateTime occurredAt,
        List<String> tags
) {
}
