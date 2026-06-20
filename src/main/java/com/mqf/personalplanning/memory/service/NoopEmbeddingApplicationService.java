package com.mqf.personalplanning.memory.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@ConditionalOnProperty(name = "app.ai.embedding.enabled", havingValue = "false")
public class NoopEmbeddingApplicationService implements EmbeddingApplicationService {

    @Override
    public void generateForMemory(UUID userId, UUID memoryRecordId) {
    }
}
