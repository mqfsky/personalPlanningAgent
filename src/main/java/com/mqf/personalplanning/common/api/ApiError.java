package com.mqf.personalplanning.common.api;

import java.util.Map;

public record ApiError(String code, String message, String debugId, Map<String, String> fieldErrors) {
}
