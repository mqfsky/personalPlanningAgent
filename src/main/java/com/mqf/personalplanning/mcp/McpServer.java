package com.mqf.personalplanning.mcp;

import java.time.OffsetDateTime;
import java.util.UUID;

public record McpServer(
        UUID id,
        String name,
        String endpoint,
        boolean enabled,
        String configJson,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
