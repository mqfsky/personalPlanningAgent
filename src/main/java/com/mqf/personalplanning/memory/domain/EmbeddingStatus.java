package com.mqf.personalplanning.memory.domain;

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
}
