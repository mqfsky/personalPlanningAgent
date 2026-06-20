package com.mqf.personalplanning.ai;

import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;

public interface AiExtractionService {
    MemoryExtractionDraft extract(String rawText);
}
