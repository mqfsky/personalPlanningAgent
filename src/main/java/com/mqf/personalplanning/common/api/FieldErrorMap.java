package com.mqf.personalplanning.common.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class FieldErrorMap {

    private FieldErrorMap() {
    }

    public static Map<String, String> empty() {
        return Collections.emptyMap();
    }

    public static Map<String, String> ordered() {
        return new LinkedHashMap<>();
    }
}
