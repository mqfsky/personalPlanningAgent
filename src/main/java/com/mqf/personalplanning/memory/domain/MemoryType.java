package com.mqf.personalplanning.memory.domain;

import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import org.springframework.http.HttpStatus;

import java.util.Arrays;

public enum MemoryType {
    TASK("task"),
    IDEA("idea"),
    LEARNING("learning"),
    INTERVIEW("interview"),
    PROJECT("project"),
    LIFE("life"),
    REVIEW("review"),
    OTHER("other");

    private final String wireValue;

    MemoryType(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static MemoryType fromWireValue(String value) {
        return Arrays.stream(values())
                .filter(type -> type.wireValue.equals(value))
                .findFirst()
                .orElseThrow(() -> new ApiException(
                        ErrorCode.INVALID_AI_OUTPUT,
                        HttpStatus.BAD_REQUEST,
                        "Invalid memory type: " + value
                ));
    }
}
