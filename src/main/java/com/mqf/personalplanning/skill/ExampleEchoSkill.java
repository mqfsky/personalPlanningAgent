package com.mqf.personalplanning.skill;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ExampleEchoSkill implements Skill {

    private static final String INPUT_SCHEMA_JSON =
            "{\"type\":\"object\",\"properties\":{\"message\":{\"type\":\"string\"}},\"required\":[\"message\"]}";

    private final ObjectMapper objectMapper;

    public ExampleEchoSkill(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public SkillDescriptor descriptor() {
        return new SkillDescriptor(
                "echo",
                "Echoes the provided message for smoke testing.",
                true,
                INPUT_SCHEMA_JSON
        );
    }

    @Override
    public JsonNode invoke(JsonNode input) {
        JsonNode message = input == null ? null : input.get("message");
        if (message == null || !message.isTextual() || message.asText().isBlank()) {
            throw new ApiException(
                    ErrorCode.SKILL_INVOCATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "message is required"
            );
        }

        return objectMapper.createObjectNode().put("message", message.asText());
    }
}
