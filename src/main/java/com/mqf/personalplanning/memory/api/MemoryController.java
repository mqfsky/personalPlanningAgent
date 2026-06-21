package com.mqf.personalplanning.memory.api;

import com.mqf.personalplanning.auth.AppUser;
import com.mqf.personalplanning.auth.CurrentUser;
import com.mqf.personalplanning.auth.UserPrincipal;
import com.mqf.personalplanning.auth.UserRepository;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ApiResponse;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.memory.api.dto.IngestMemoryRequest;
import com.mqf.personalplanning.memory.api.dto.MemoryResponse;
import com.mqf.personalplanning.memory.api.dto.PatchMemoryRequest;
import com.mqf.personalplanning.memory.api.dto.SemanticMemoryResponse;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.domain.NormalizedTag;
import com.mqf.personalplanning.memory.domain.TagNormalizer;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import com.mqf.personalplanning.memory.service.MemoryIngestService;
import com.mqf.personalplanning.memory.service.MemorySemanticSearchService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/memories")
public class MemoryController {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;
    private static final int MAX_TAG_LENGTH = 80;
    private static final String DEFAULT_SOURCE = "manual";

    private final MemoryIngestService ingestService;
    private final MemorySemanticSearchService semanticSearchService;
    private final MemoryRepository memoryRepository;
    private final UserRepository userRepository;
    private final TagNormalizer tagNormalizer;

    public MemoryController(
            MemoryIngestService ingestService,
            MemorySemanticSearchService semanticSearchService,
            MemoryRepository memoryRepository,
            UserRepository userRepository,
            @Value("${app.ai.extraction.max-tags:8}") int maxTags
    ) {
        this.ingestService = ingestService;
        this.semanticSearchService = semanticSearchService;
        this.memoryRepository = memoryRepository;
        this.userRepository = userRepository;
        this.tagNormalizer = new TagNormalizer(maxTags);
    }

    @PostMapping("/ingest")
    public ApiResponse<MemoryResponse> ingest(
            Authentication authentication,
            @Valid @RequestBody IngestMemoryRequest request
    ) {
        CurrentUser user = currentUser(authentication);
        String source = normalizeSource(request.source());
        MemoryIngestService.IngestedMemory memory = ingestService.ingest(user.id(), request.text(), source);

        return ApiResponse.ok(MemoryResponse.from(memory, source));
    }

    @GetMapping
    public ApiResponse<ItemsResponse<MemoryResponse>> search(
            Authentication authentication,
            @RequestParam(required = false) OffsetDateTime from,
            @RequestParam(required = false) OffsetDateTime to,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer limit
    ) {
        CurrentUser user = currentUser(authentication);
        MemoryRepository.MemorySearchCriteria criteria = new MemoryRepository.MemorySearchCriteria(
                from,
                to,
                parseMemoryType(type),
                normalizedTagName(tag),
                blankToNull(keyword),
                normalizeLimit(limit)
        );

        List<MemoryResponse> items = memoryRepository.search(user.id(), criteria).stream()
                .map(MemoryResponse::from)
                .toList();

        return ApiResponse.ok(new ItemsResponse<>(items));
    }

    @GetMapping("/semantic-search")
    public ApiResponse<ItemsResponse<SemanticMemoryResponse>> semanticSearch(
            Authentication authentication,
            @RequestParam String query,
            @RequestParam(required = false) Integer limit
    ) {
        CurrentUser user = currentUser(authentication);
        List<SemanticMemoryResponse> items = semanticSearchService.search(user.id(), query, limit).stream()
                .map(SemanticMemoryResponse::from)
                .toList();

        return ApiResponse.ok(new ItemsResponse<>(items));
    }

    @GetMapping("/{id}")
    public ApiResponse<MemoryResponse> detail(Authentication authentication, @PathVariable UUID id) {
        CurrentUser user = currentUser(authentication);
        return ApiResponse.ok(memoryRepository.findDetail(user.id(), id)
                .map(MemoryResponse::from)
                .orElseThrow(() -> notFound("Memory not found")));
    }

    @PatchMapping("/{id}")
    public ApiResponse<MemoryResponse> patch(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody PatchMemoryRequest request
    ) {
        CurrentUser user = currentUser(authentication);
        MemoryRepository.MemoryPatch patch = new MemoryRepository.MemoryPatch(
                request.title(),
                parseMemoryType(request.type()),
                request.summary(),
                request.occurredAt(),
                normalizeTags(request.tags()),
                request.tags() != null
        );

        return ApiResponse.ok(memoryRepository.patch(user.id(), id, patch)
                .map(MemoryResponse::from)
                .orElseThrow(() -> notFound("Memory not found")));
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

    private List<NormalizedTag> normalizeTags(List<String> tags) {
        if (tags == null) {
            return null;
        }
        List<NormalizedTag> normalizedTags = tagNormalizer.normalize(tags);
        validateTags(normalizedTags);
        return normalizedTags;
    }

    private String normalizedTagName(String tag) {
        if (tag == null) {
            return null;
        }
        return tagNormalizer.normalize(List.of(tag)).stream()
                .findFirst()
                .map(NormalizedTag::normalizedName)
                .orElse(null);
    }

    private MemoryType parseMemoryType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        try {
            return MemoryType.fromWireValue(type);
        } catch (ApiException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "Invalid memory type");
        }
    }

    private void validateTags(List<NormalizedTag> tags) {
        for (NormalizedTag tag : tags) {
            if (tag.name().length() > MAX_TAG_LENGTH || tag.normalizedName().length() > MAX_TAG_LENGTH) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "Invalid tag");
            }
        }
    }

    private String normalizeSource(String source) {
        if (source == null || source.isBlank()) {
            return DEFAULT_SOURCE;
        }
        return source;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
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

    private ApiException notFound(String message) {
        return new ApiException(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND, message);
    }

    private ApiException authenticationRequired() {
        return new ApiException(ErrorCode.AUTHENTICATION_REQUIRED, HttpStatus.UNAUTHORIZED, "Authentication required");
    }

    public record ItemsResponse<T>(List<T> items) {
    }
}
