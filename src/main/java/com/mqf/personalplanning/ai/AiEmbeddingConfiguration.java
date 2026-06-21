package com.mqf.personalplanning.ai;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

@AutoConfiguration(afterName = "org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration")
public class AiEmbeddingConfiguration {

    @Bean
    @ConditionalOnProperty(name = "app.ai.embedding.enabled", havingValue = "true")
    @ConditionalOnProperty(name = "app.ai.embedding.provider", havingValue = "siliconflow")
    SiliconFlowEmbeddingPort siliconFlowEmbeddingPort(
            RestClient.Builder restClientBuilder,
            @Value("${app.ai.embedding.siliconflow.base-url}") String baseUrl,
            @Value("${app.ai.embedding.siliconflow.api-key}") String apiKey,
            @Value("${app.ai.embedding.siliconflow.model}") String model,
            @Value("${app.ai.embedding.dimensions}") int dimensions
    ) {
        return new SiliconFlowEmbeddingPort(restClientBuilder, baseUrl, apiKey, model, dimensions);
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.embedding.enabled", havingValue = "true")
    @ConditionalOnBean(EmbeddingModel.class)
    @ConditionalOnMissingBean(EmbeddingPort.class)
    SpringAiEmbeddingPort springAiEmbeddingPort(EmbeddingModel embeddingModel) {
        return new SpringAiEmbeddingPort(embeddingModel);
    }
}
