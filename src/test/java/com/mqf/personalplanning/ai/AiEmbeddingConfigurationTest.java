package com.mqf.personalplanning.ai;

import org.junit.jupiter.api.Test;
import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiEmbeddingConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withPropertyValues("app.ai.embedding.enabled=true")
            .withPropertyValues("spring.ai.openai.api-key=test-key")
            .withPropertyValues("spring.ai.openai.base-url=http://localhost:65535")
            .withConfiguration(AutoConfigurations.of(
                    OpenAiEmbeddingAutoConfiguration.class,
                    AiEmbeddingConfiguration.class
            ));

    @Test
    void enabledOpenAiEmbeddingAutoConfigurationCreatesSpringAiEmbeddingPort() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(EmbeddingPort.class);
            assertThat(context).hasSingleBean(SpringAiEmbeddingPort.class);
        });
    }

    @Test
    void autoConfigurationImportsRegistersAiEmbeddingConfiguration() throws Exception {
        List<String> imports = new ArrayList<>();
        var resources = getClass().getClassLoader()
                .getResources("META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports");
        while (resources.hasMoreElements()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    resources.nextElement().openStream(),
                    StandardCharsets.UTF_8
            ))) {
                imports.addAll(reader.lines().toList());
            }
        }

        assertThat(imports).contains(AiEmbeddingConfiguration.class.getName());
    }
}
