package com.mqf.personalplanning.memory.api;

import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.CurrentUser;
import com.mqf.personalplanning.auth.UserPrincipal;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ApiResponse;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.api.dto.TagResponse;
import com.mqf.personalplanning.memory.repository.MemoryTagRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tags")
public class TagController {

    private final MemoryTagRepository tagRepository;
    private final UserRepository userRepository;

    public TagController(MemoryTagRepository tagRepository, UserRepository userRepository) {
        this.tagRepository = tagRepository;
        this.userRepository = userRepository;
    }

    @GetMapping
    public ApiResponse<ItemsResponse<TagResponse>> list(Authentication authentication) {
        CurrentUser user = currentUser(authentication);
        List<TagResponse> items = tagRepository.findAll(user.id()).stream()
                .map(TagResponse::from)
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

    private ApiException authenticationRequired() {
        return new ApiException(ErrorCode.AUTHENTICATION_REQUIRED, HttpStatus.UNAUTHORIZED, "Authentication required");
    }

    public record ItemsResponse<T>(List<T> items) {
    }
}
