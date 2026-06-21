package com.mqf.personalplanning.ai;

import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

import java.util.List;

public class SiliconFlowEmbeddingPort implements EmbeddingPort {

    private final RestClient restClient;
    private final String embeddingPath;
    private final String model;
    private final int dimensions;

    public SiliconFlowEmbeddingPort(
            RestClient.Builder restClientBuilder,
            String baseUrl,
            String apiKey,
            String model,
            int dimensions
    ) {
        this.restClient = restClientBuilder
                .baseUrl(normalizeBaseUrl(baseUrl))
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();
        this.embeddingPath = embeddingPath(baseUrl);
        this.model = model;
        this.dimensions = dimensions;
    }

    @Override
    public float[] embed(String text) {
        EmbeddingResponse response = restClient.post()
                .uri(embeddingPath)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EmbeddingRequest(model, text, dimensions))
                .retrieve()
                .body(EmbeddingResponse.class);

        if (response == null || response.data() == null || response.data().isEmpty()) {
            throw new IllegalStateException("SiliconFlow embedding response is empty");
        }
        List<Double> embedding = response.data().getFirst().embedding();
        if (embedding == null || embedding.isEmpty()) {
            throw new IllegalStateException("SiliconFlow embedding vector is empty");
        }
        float[] vector = new float[embedding.size()];
        for (int i = 0; i < embedding.size(); i++) {
            vector[i] = embedding.get(i).floatValue();
        }
        return vector;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String normalized = stripTrailingSlashes(baseUrl);
        if (normalized.endsWith("/v1")) {
            return normalized.substring(0, normalized.length() - "/v1".length());
        }
        return normalized;
    }

    private static String embeddingPath(String baseUrl) {
        String normalized = stripTrailingSlashes(baseUrl);
        if (normalized.endsWith("/v1")) {
            return "/v1/embeddings";
        }
        return "/v1/embeddings";
    }

    private static String stripTrailingSlashes(String value) {
        String normalized = value == null ? "" : value.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private record EmbeddingRequest(String model, String input, int dimensions) {
    }

    private record EmbeddingResponse(List<EmbeddingData> data) {
    }

    private record EmbeddingData(List<Double> embedding) {
    }
}
