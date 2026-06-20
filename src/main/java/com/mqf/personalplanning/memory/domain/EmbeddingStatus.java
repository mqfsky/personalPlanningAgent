package com.mqf.personalplanning.memory.domain;

import java.util.Arrays;

public enum EmbeddingStatus {
    PENDING("pending"),
    COMPLETED("completed"),
    RETRYABLE_FAILED("retryable_failed"),
    FAILED("failed"),
    DISABLED("disabled");

    private final String wireValue;

    EmbeddingStatus(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static EmbeddingStatus fromWireValue(String value) {
        return Arrays.stream(values())
                .filter(status -> status.wireValue.equals(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown embedding status: " + value));
    }
}
