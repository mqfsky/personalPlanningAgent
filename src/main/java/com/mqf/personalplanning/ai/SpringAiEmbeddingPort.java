package com.mqf.personalplanning.ai;

import org.springframework.ai.embedding.EmbeddingModel;

public class SpringAiEmbeddingPort implements EmbeddingPort {

    private final EmbeddingModel embeddingModel;

    public SpringAiEmbeddingPort(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    @Override
    public float[] embed(String text) {
        return embeddingModel.embed(text);
    }
}
