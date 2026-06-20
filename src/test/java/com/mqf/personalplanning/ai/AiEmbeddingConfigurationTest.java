package com.mqf.personalplanning.ai;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiEmbeddingConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withPropertyValues("app.ai.embedding.enabled=true")
            .withBean(EmbeddingModel.class, TestEmbeddingModel::new)
            .withUserConfiguration(AiEmbeddingConfiguration.class);

    @Test
    void enabledEmbeddingWithModelCreatesSpringAiEmbeddingPort() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(EmbeddingPort.class);
            assertThat(context).hasSingleBean(SpringAiEmbeddingPort.class);
        });
    }

    static class TestEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            return new EmbeddingResponse(List.of(new Embedding(new float[]{1.0f}, 0)));
        }

        @Override
        public float[] embed(Document document) {
            return new float[]{1.0f};
        }
    }
}
