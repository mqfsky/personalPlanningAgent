package com.mqf.personalplanning.memory.api;

import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.CurrentUser;
import com.mqf.personalplanning.auth.UserPrincipal;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ApiResponse;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.api.dto.ActionResponse;
import com.mqf.personalplanning.memory.domain.ActionStatus;
import com.mqf.personalplanning.memory.repository.ExtractedActionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/actions")
public class ActionController {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;

    private final ExtractedActionRepository actionRepository;
    private final UserRepository userRepository;

    public ActionController(ExtractedActionRepository actionRepository, UserRepository userRepository) {
        this.actionRepository = actionRepository;
        this.userRepository = userRepository;
    }

    @GetMapping
    public ApiResponse<ItemsResponse<ActionResponse>> search(
            Authentication authentication,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) OffsetDateTime dueFrom,
            @RequestParam(required = false) OffsetDateTime dueTo,
            @RequestParam(required = false) UUID memoryId,
            @RequestParam(required = false) Integer limit
    ) {
        CurrentUser user = currentUser(authentication);
        ExtractedActionRepository.ActionSearchCriteria criteria =
                new ExtractedActionRepository.ActionSearchCriteria(
                        parseStatus(status),
                        dueFrom,
                        dueTo,
                        memoryId,
                        normalizeLimit(limit)
                );
        List<ActionResponse> items = actionRepository.search(user.id(), criteria).stream()
                .map(ActionResponse::from)
                .toList();

        return ApiResponse.ok(new ItemsResponse<>(items));
    }

    private CurrentUser currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw authenticationRequired();
        }

        if (authentication.getPrincipal() instanceof UserPrincipal principal) {
            return CurrentUser.fromPrincipal(principal);
        }

        return userRepository.findByUsername(authentication.getName())
                .map(this::fromUser)
                .orElseThrow(this::authenticationRequired);
    }

    private CurrentUser fromUser(AppUser user) {
        return new CurrentUser(user.id(), user.username(), user.role());
    }

    private int normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit <= 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "limit must be positive");
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private ActionStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ActionStatus.fromWireValue(status);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "Invalid action status: " + status);
        }
    }

    private ApiException authenticationRequired() {
        return new ApiException(ErrorCode.AUTHENTICATION_REQUIRED, HttpStatus.UNAUTHORIZED, "Authentication required");
    }

    public record ItemsResponse<T>(List<T> items) {
    }
}
