package com.mqf.personalplanning.mcp;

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
@RequestMapping("/api/mcp")
public class McpController {

    private static final Logger LOGGER = LoggerFactory.getLogger(McpController.class);

    private final McpServerRepository serverRepository;
    private final McpToolProxy toolProxy;
    private final McpInvocationRepository invocationRepository;

    public McpController(
            McpServerRepository serverRepository,
            McpToolProxy toolProxy,
            McpInvocationRepository invocationRepository
    ) {
        this.serverRepository = serverRepository;
        this.toolProxy = toolProxy;
        this.invocationRepository = invocationRepository;
    }

    @GetMapping("/servers")
    public ApiResponse<ItemsResponse<McpServer>> servers() {
        return ApiResponse.ok(new ItemsResponse<>(serverRepository.findEnabled()));
    }

    @PostMapping("/tools/{name}/invoke")
    public ApiResponse<McpToolInvocationResult> invoke(
            Authentication authentication,
            @PathVariable String name,
            @RequestBody(required = false) JsonNode input
    ) {
        JsonNode invocationInput = input == null ? NullNode.getInstance() : input;
        UUID userId = userId(authentication);

        JsonNode output;
        try {
            output = toolProxy.invoke(name, invocationInput);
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
                    ErrorCode.MCP_INVOCATION_FAILED,
                    exception.getMessage()
            );
            throw new ApiException(
                    ErrorCode.MCP_INVOCATION_FAILED,
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "MCP invocation failed"
            );
        }

        logInvocation(userId, name, invocationInput, output, true, null, null);
        return ApiResponse.ok(new McpToolInvocationResult(name, output));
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
            LOGGER.warn("MCP invocation audit log failed toolName={} success={}", name, success, exception);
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

    public record McpToolInvocationResult(String toolName, JsonNode output) {
    }
}
