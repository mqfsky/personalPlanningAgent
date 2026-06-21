package com.mqf.personalplanning.memory.service;

import com.mqf.personalplanning.ai.EmbeddingPort;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.repository.MemoryEmbeddingRepository;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MemorySemanticSearchService {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 50;
    private static final String QUERY_EMBEDDING_FAILED_MESSAGE = "Query embedding failed";

    private final Optional<EmbeddingPort> embeddingPort;
    private final MemoryEmbeddingRepository embeddingRepository;
    private final MemoryRepository memoryRepository;
    private final int dimensions;

    public MemorySemanticSearchService(
            Optional<EmbeddingPort> embeddingPort,
            MemoryEmbeddingRepository embeddingRepository,
            MemoryRepository memoryRepository,
            @Value("${app.ai.embedding.dimensions}") int dimensions
    ) {
        this.embeddingPort = embeddingPort;
        this.embeddingRepository = embeddingRepository;
        this.memoryRepository = memoryRepository;
        this.dimensions = dimensions;
    }

    public List<SemanticMemory> search(UUID userId, String query, Integer limit) {
        String normalizedQuery = normalizeQuery(query);
        int normalizedLimit = normalizeLimit(limit);
        float[] queryVector = embedQuery(normalizedQuery);

        return embeddingRepository.semanticSearch(userId, queryVector, normalizedLimit).stream()
                .flatMap(result -> memoryRepository.findDetail(userId, result.memoryRecordId())
                        .map(detail -> new SemanticMemory(detail, result.similarity(), result.distance()))
                        .stream())
                .toList();
    }

    private String normalizeQuery(String query) {
        if (query == null || query.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "query must not be blank");
        }
        return query.trim();
    }

    private int normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit <= 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "limit must be positive");
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private float[] embedQuery(String query) {
        EmbeddingPort port = embeddingPort.orElseThrow(this::embeddingFailed);
        float[] vector;
        try {
            vector = port.embed(query);
        } catch (RuntimeException exception) {
            throw embeddingFailed();
        }

        if (vector == null || vector.length != dimensions) {
            throw embeddingFailed();
        }

        return vector;
    }

    private ApiException embeddingFailed() {
        return new ApiException(
                ErrorCode.EMBEDDING_FAILED,
                HttpStatus.BAD_GATEWAY,
                QUERY_EMBEDDING_FAILED_MESSAGE
        );
    }

    public record SemanticMemory(MemoryRepository.MemoryDetail detail, double similarity, double distance) {
    }
}
