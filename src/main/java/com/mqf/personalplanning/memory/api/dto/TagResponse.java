package com.mqf.personalplanning.memory.api.dto;

import com.mqf.personalplanning.memory.model.MemoryTag;

import java.util.UUID;

public record TagResponse(
        UUID id,
        String name,
        String normalizedName
) {

    public static TagResponse from(MemoryTag tag) {
        return new TagResponse(tag.id(), tag.name(), tag.normalizedName());
    }
}
