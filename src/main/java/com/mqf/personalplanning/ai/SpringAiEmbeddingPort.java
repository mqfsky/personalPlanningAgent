package com.mqf.personalplanning.ai;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.ai.embedding.enabled", havingValue = "true")
@ConditionalOnBean(EmbeddingModel.class)
@ConditionalOnMissingBean(EmbeddingPort.class)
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
