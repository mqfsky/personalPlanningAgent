package com.mqf.personalplanning.ai;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(afterName = "org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration")
public class AiEmbeddingConfiguration {

    @Bean
    @ConditionalOnProperty(name = "app.ai.embedding.enabled", havingValue = "true")
    @ConditionalOnBean(EmbeddingModel.class)
    @ConditionalOnMissingBean(EmbeddingPort.class)
    SpringAiEmbeddingPort springAiEmbeddingPort(EmbeddingModel embeddingModel) {
        return new SpringAiEmbeddingPort(embeddingModel);
    }
}
