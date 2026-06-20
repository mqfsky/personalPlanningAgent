package com.mqf.personalplanning.memory.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record IngestMemoryRequest(
        @NotBlank @Size(max = 12000) String text,
        @Size(max = 60) String source
) {
}
