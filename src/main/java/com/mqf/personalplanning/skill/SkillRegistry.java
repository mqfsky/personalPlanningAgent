package com.mqf.personalplanning.skill;

import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class SkillRegistry {

    private final Map<String, Skill> skillsByName;

    public SkillRegistry(List<Skill> skills) {
        this.skillsByName = skills.stream()
                .filter(skill -> skill.descriptor().enabled())
                .collect(Collectors.toUnmodifiableMap(
                        skill -> skill.descriptor().name(),
                        Function.identity()
                ));
    }

    public List<SkillDescriptor> list() {
        return skillsByName.values().stream()
                .map(Skill::descriptor)
                .sorted(Comparator.comparing(SkillDescriptor::name))
                .toList();
    }

    public Skill get(String name) {
        Skill skill = skillsByName.get(name);
        if (skill == null) {
            throw new ApiException(
                    ErrorCode.NOT_FOUND,
                    HttpStatus.NOT_FOUND,
                    "Skill not found: " + name
            );
        }
        return skill;
    }
}
