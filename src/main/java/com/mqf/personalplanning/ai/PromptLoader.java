package com.mqf.personalplanning.ai;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Component
public class PromptLoader {

    private static final String MEMORY_EXTRACTION_SYSTEM_PROMPT =
            "classpath:prompts/memory-extraction-system.md";

    private final String systemPrompt;

    public PromptLoader(String systemPrompt) {
        this.systemPrompt = Objects.requireNonNull(systemPrompt, "systemPrompt");
    }

    @Autowired
    public PromptLoader(ResourceLoader resourceLoader) {
        this(loadPrompt(resourceLoader));
    }

    public String systemPrompt() {
        return systemPrompt;
    }

    private static String loadPrompt(ResourceLoader resourceLoader) {
        Resource resource = resourceLoader.getResource(MEMORY_EXTRACTION_SYSTEM_PROMPT);
        try (InputStream inputStream = resource.getInputStream()) {
            return StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to load memory extraction prompt", exception);
        }
    }
}
