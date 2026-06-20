package com.mqf.personalplanning.skill;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.mqf.personalplanning.auth.UserPrincipal;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ApiResponse;
import com.mqf.personalplanning.common.api.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/skills")
public class SkillController {

    private static final Logger LOGGER = LoggerFactory.getLogger(SkillController.class);

    private final SkillRegistry skillRegistry;
    private final SkillInvocationRepository invocationRepository;

    public SkillController(SkillRegistry skillRegistry, SkillInvocationRepository invocationRepository) {
        this.skillRegistry = skillRegistry;
        this.invocationRepository = invocationRepository;
    }

    @GetMapping
    public ApiResponse<ItemsResponse<SkillDescriptor>> list() {
        return ApiResponse.ok(new ItemsResponse<>(skillRegistry.list()));
    }

    @PostMapping("/{name}/invoke")
    public ApiResponse<SkillInvocationResult> invoke(
            Authentication authentication,
            @PathVariable String name,
            @RequestBody(required = false) JsonNode input
    ) {
        JsonNode invocationInput = input == null ? NullNode.getInstance() : input;
        UUID userId = userId(authentication);

        JsonNode output;
        try {
            Skill skill = skillRegistry.get(name);
            output = skill.invoke(invocationInput);
        } catch (ApiException exception) {
            logInvocation(
                    userId,
                    name,
                    invocationInput,
                    null,
                    false,
                    exception.errorCode(),
                    exception.getMessage()
            );
            throw exception;
        } catch (RuntimeException exception) {
            logInvocation(
                    userId,
                    name,
                    invocationInput,
                    null,
                    false,
                    ErrorCode.SKILL_INVOCATION_FAILED,
                    exception.getMessage()
            );
            throw new ApiException(
                    ErrorCode.SKILL_INVOCATION_FAILED,
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Skill invocation failed"
            );
        }

        logInvocation(userId, name, invocationInput, output, true, null, null);
        return ApiResponse.ok(new SkillInvocationResult(name, output));
    }

    private void logInvocation(
            UUID userId,
            String name,
            JsonNode input,
            JsonNode output,
            boolean success,
            ErrorCode errorCode,
            String errorMessage
    ) {
        try {
            invocationRepository.log(userId, name, input, output, success, errorCode, errorMessage);
        } catch (RuntimeException exception) {
            LOGGER.warn("Skill invocation audit log failed skillName={} success={}", name, success, exception);
        }
    }

    private UUID userId(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal.id();
        }
        return null;
    }

    public record ItemsResponse<T>(List<T> items) {
    }
}
