package com.mqf.personalplanning.memory.domain;

import java.util.Arrays;

public enum ActionStatus {
    OPEN("open"),
    DONE("done"),
    DISMISSED("dismissed");

    private final String wireValue;

    ActionStatus(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static ActionStatus fromWireValue(String value) {
        return Arrays.stream(values())
                .filter(status -> status.wireValue.equals(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown action status: " + value));
    }
}
