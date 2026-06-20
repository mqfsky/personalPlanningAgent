package com.mqf.personalplanning.memory.model;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MemoryTag(UUID id, UUID userId, String name, String normalizedName, OffsetDateTime createdAt) {
}
