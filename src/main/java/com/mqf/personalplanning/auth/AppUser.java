package com.mqf.personalplanning.auth;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AppUser(
        UUID id,
        String username,
        String passwordHash,
        UserRole role,
        boolean enabled,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
