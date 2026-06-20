package com.mqf.personalplanning.memory.domain;

import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;

public class MemoryExtractionValidator {

    private static final int MAX_TITLE_LENGTH = 180;
    private static final int MAX_TAG_LENGTH = 80;

    private final TagNormalizer normalizer;
    private final int maxActions;

    public MemoryExtractionValidator(TagNormalizer normalizer, int maxActions) {
        this.normalizer = normalizer;
        this.maxActions = Math.max(0, maxActions);
    }

    public MemoryExtractionDraft validate(MemoryExtractionDraft draft) {
        if (draft == null) {
            throw invalid("draft is required");
        }

        validateTitle("title", draft.title());
        if (isBlank(draft.summary())) {
            throw invalid("summary is required");
        }
        if (draft.occurredAt() == null) {
            throw invalid("occurredAt is required");
        }

        MemoryType type = draft.type() == null ? MemoryType.OTHER : draft.type();
        List<NormalizedTag> normalizedTags = normalizer.normalize(draft.tags());
        validateTags(normalizedTags);
        List<String> normalizedTagNames = normalizedTags.stream().map(NormalizedTag::name).toList();
        List<ExtractedActionDraft> actions = filterAndValidateActions(draft.actions());

        return new MemoryExtractionDraft(
                draft.title(),
                draft.summary(),
                type,
                draft.occurredAt(),
                normalizedTagNames,
                actions
        );
    }

    private void validateTags(List<NormalizedTag> tags) {
        for (NormalizedTag tag : tags) {
            if (tag.name().length() > MAX_TAG_LENGTH || tag.normalizedName().length() > MAX_TAG_LENGTH) {
                throw invalid("tags must be at most " + MAX_TAG_LENGTH + " characters");
            }
        }
    }

    private List<ExtractedActionDraft> filterAndValidateActions(List<ExtractedActionDraft> rawActions) {
        if (rawActions == null) {
            return List.of();
        }

        List<ExtractedActionDraft> actions = new ArrayList<>();
        for (ExtractedActionDraft action : rawActions) {
            if (action == null || isBlank(action.title())) {
                continue;
            }
            validateTitle("actions.title", action.title());
            actions.add(action);
        }

        if (actions.size() > maxActions) {
            throw invalid("actions exceeds maximum of " + maxActions);
        }

        return List.copyOf(actions);
    }

    private void validateTitle(String fieldName, String value) {
        if (isBlank(value)) {
            throw invalid(fieldName + " is required");
        }
        if (value.length() > MAX_TITLE_LENGTH) {
            throw invalid(fieldName + " must be at most " + MAX_TITLE_LENGTH + " characters");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private ApiException invalid(String message) {
        return new ApiException(ErrorCode.INVALID_AI_OUTPUT, HttpStatus.BAD_REQUEST, message);
    }
}
