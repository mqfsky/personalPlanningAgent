package com.mqf.personalplanning.skill;

import com.fasterxml.jackson.databind.JsonNode;

public interface Skill {

    SkillDescriptor descriptor();

    JsonNode invoke(JsonNode input);
}
