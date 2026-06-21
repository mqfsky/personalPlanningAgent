package com.mqf.personalplanning.memory.api.dto;

import com.mqf.personalplanning.memory.repository.MemoryRepository;
import com.mqf.personalplanning.memory.service.MemorySemanticSearchService;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record SemanticMemoryResponse(
        UUID id,
        String title,
        String summary,
        String type,
        OffsetDateTime occurredAt,
        String source,
        String embeddingStatus,
        List<String> tags,
        List<ActionResponse> actions,
        double similarity,
        double distance
) {

    public static SemanticMemoryResponse from(MemorySemanticSearchService.SemanticMemory semanticMemory) {
        MemoryRepository.MemoryDetail detail = semanticMemory.detail();
        return new SemanticMemoryResponse(
                detail.record().id(),
                detail.record().normalizedTitle(),
                detail.record().summary(),
                detail.record().type().wireValue(),
                detail.record().occurredAt(),
                detail.record().source(),
                detail.record().embeddingStatus().wireValue(),
                detail.tags().stream().map(tag -> tag.name()).toList(),
                detail.actions().stream().map(ActionResponse::from).toList(),
                semanticMemory.similarity(),
                semanticMemory.distance()
        );
    }
}
