package com.mqf.personalplanning.memory.domain;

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
}
