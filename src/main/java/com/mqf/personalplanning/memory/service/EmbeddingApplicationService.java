package com.mqf.personalplanning.memory.service;

import java.util.UUID;

public interface EmbeddingApplicationService {
    void generateForMemory(UUID userId, UUID memoryRecordId);
}
