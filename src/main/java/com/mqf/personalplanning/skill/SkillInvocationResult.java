package com.mqf.personalplanning.skill;

import com.fasterxml.jackson.databind.JsonNode;

public record SkillInvocationResult(String name, JsonNode output) {
}
