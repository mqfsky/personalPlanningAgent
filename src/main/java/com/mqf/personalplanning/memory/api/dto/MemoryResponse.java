package com.mqf.personalplanning.memory.api.dto;

import com.mqf.personalplanning.memory.repository.MemoryRepository;
import com.mqf.personalplanning.memory.service.MemoryIngestService;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record MemoryResponse(
        UUID id,
        String title,
        String summary,
        String type,
        OffsetDateTime occurredAt,
        String source,
        String embeddingStatus,
        List<String> tags,
        List<ActionResponse> actions
) {

    public static MemoryResponse from(MemoryIngestService.IngestedMemory memory, String source) {
        return new MemoryResponse(
                memory.id(),
                memory.title(),
                memory.summary(),
                memory.type().wireValue(),
                memory.occurredAt(),
                source,
                memory.embeddingStatus().wireValue(),
                memory.tags().stream().map(tag -> tag.name()).toList(),
                memory.actions().stream().map(ActionResponse::from).toList()
        );
    }

    public static MemoryResponse from(MemoryRepository.MemoryDetail detail) {
        return new MemoryResponse(
                detail.record().id(),
                detail.record().normalizedTitle(),
                detail.record().summary(),
                detail.record().type().wireValue(),
                detail.record().occurredAt(),
                detail.record().source(),
                detail.record().embeddingStatus().wireValue(),
                detail.tags().stream().map(tag -> tag.name()).toList(),
                detail.actions().stream().map(ActionResponse::from).toList()
        );
    }
}
