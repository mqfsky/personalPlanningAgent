package com.mqf.personalplanning.memory.service;

import com.mqf.personalplanning.ai.AiExtractionService;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.common.time.AppClock;
import com.mqf.personalplanning.memory.domain.ActionStatus;
import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.domain.ExtractedActionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionDraft;
import com.mqf.personalplanning.memory.domain.MemoryExtractionValidator;
import com.mqf.personalplanning.memory.domain.MemoryType;
import com.mqf.personalplanning.memory.domain.TagNormalizer;
import com.mqf.personalplanning.memory.model.ExtractedAction;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.model.MemoryTag;
import com.mqf.personalplanning.memory.repository.ExtractedActionRepository;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import com.mqf.personalplanning.memory.repository.MemoryTagRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class MemoryIngestService {

    private static final int MAX_RAW_TEXT_LENGTH = 12_000;
    private static final int MAX_SOURCE_LENGTH = 60;
    private static final String DEFAULT_SOURCE = "manual";

    private final AiExtractionService aiExtractionService;
    private final MemoryRepository memoryRepository;
    private final MemoryTagRepository tagRepository;
    private final ExtractedActionRepository actionRepository;
    private final EmbeddingApplicationService embeddingApplicationService;
    private final boolean embeddingEnabled;
    private final Clock clock;
    private final TagNormalizer tagNormalizer;
    private final MemoryExtractionValidator extractionValidator;
    private final TransactionTemplate embeddingFailureTransaction;

    public MemoryIngestService(
            AiExtractionService aiExtractionService,
            MemoryRepository memoryRepository,
            MemoryTagRepository tagRepository,
            ExtractedActionRepository actionRepository,
            EmbeddingApplicationService embeddingApplicationService,
            @Value("${app.ai.embedding.enabled:false}") boolean embeddingEnabled,
            @Value("${app.ai.extraction.max-tags:8}") int maxTags,
            @Value("${app.ai.extraction.max-actions:5}") int maxActions,
            Clock clock,
            PlatformTransactionManager transactionManager
    ) {
        this.aiExtractionService = aiExtractionService;
        this.memoryRepository = memoryRepository;
        this.tagRepository = tagRepository;
        this.actionRepository = actionRepository;
        this.embeddingApplicationService = embeddingApplicationService;
        this.embeddingEnabled = embeddingEnabled;
        this.clock = clock;
        this.tagNormalizer = new TagNormalizer(maxTags);
        this.extractionValidator = new MemoryExtractionValidator(this.tagNormalizer, maxActions);
        this.embeddingFailureTransaction = new TransactionTemplate(transactionManager);
        this.embeddingFailureTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public IngestedMemory ingest(UUID userId, String rawText, String source) {
        validateUserId(userId);
        String normalizedSource = normalizeSource(source);
        validateRawText(rawText);

        OffsetDateTime now = AppClock.now(clock);
        MemoryExtractionDraft draft = extractionValidator.validate(aiExtractionService.extract(rawText));
        UUID recordId = UUID.randomUUID();
        EmbeddingStatus embeddingStatus = embeddingEnabled ? EmbeddingStatus.PENDING : EmbeddingStatus.DISABLED;
        MemoryRecord record = new MemoryRecord(
                recordId,
                userId,
                rawText,
                draft.title(),
                draft.summary(),
                draft.type(),
                draft.occurredAt(),
                normalizedSource,
                embeddingStatus,
                now,
                now
        );
        memoryRepository.insert(record);

        List<MemoryTag> tags = tagNormalizer.normalize(draft.tags()).stream()
                .map(tag -> tagRepository.findOrCreate(userId, tag, now))
                .toList();
        tags.forEach(tag -> tagRepository.link(userId, recordId, tag.id()));

        List<ExtractedAction> actions = draft.actions().stream()
                .map(action -> toAction(userId, recordId, action, now))
                .toList();
        actions.forEach(actionRepository::insert);

        if (embeddingEnabled) {
            registerEmbeddingGeneration(userId, recordId);
        }

        return new IngestedMemory(
                recordId,
                record.normalizedTitle(),
                record.summary(),
                record.type(),
                tags,
                actions,
                record.occurredAt(),
                record.embeddingStatus()
        );
    }

    private void validateUserId(UUID userId) {
        if (userId == null) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "userId must not be null"
            );
        }
    }

    private String normalizeSource(String source) {
        if (source == null || source.isBlank()) {
            return DEFAULT_SOURCE;
        }
        if (source.length() > MAX_SOURCE_LENGTH) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "source exceeds 60 characters"
            );
        }
        return source;
    }

    private void validateRawText(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "text must not be blank"
            );
        }
        if (rawText.length() > MAX_RAW_TEXT_LENGTH) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "text exceeds 12000 characters"
            );
        }
    }

    private ExtractedAction toAction(
            UUID userId,
            UUID recordId,
            ExtractedActionDraft action,
            OffsetDateTime now
    ) {
        return new ExtractedAction(
                UUID.randomUUID(),
                userId,
                recordId,
                action.title(),
                action.dueAt(),
                action.reminderIntent(),
                ActionStatus.OPEN,
                now,
                now
        );
    }

    private void registerEmbeddingGeneration(UUID userId, UUID recordId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    generateEmbedding(userId, recordId);
                }
            });
            return;
        }

        generateEmbedding(userId, recordId);
    }

    private void generateEmbedding(UUID userId, UUID recordId) {
        try {
            embeddingApplicationService.generateForMemory(userId, recordId);
        } catch (ApiException exception) {
            if (isTerminalEmbeddingFailure(exception)) {
                throw exception;
            }
            markEmbeddingRetryableFailed(userId, recordId);
        } catch (RuntimeException exception) {
            markEmbeddingRetryableFailed(userId, recordId);
        }
    }

    private boolean isTerminalEmbeddingFailure(ApiException exception) {
        return exception.errorCode() == ErrorCode.EMBEDDING_FAILED
                && exception.status() == HttpStatus.BAD_GATEWAY
                && "embedding dimension mismatch".equals(exception.getMessage());
    }

    private void markEmbeddingRetryableFailed(UUID userId, UUID recordId) {
        embeddingFailureTransaction.executeWithoutResult(status ->
                memoryRepository.updateEmbeddingStatus(userId, recordId, EmbeddingStatus.RETRYABLE_FAILED)
        );
    }

    public record IngestedMemory(
            UUID id,
            String title,
            String summary,
            MemoryType type,
            List<MemoryTag> tags,
            List<ExtractedAction> actions,
            OffsetDateTime occurredAt,
            EmbeddingStatus embeddingStatus
    ) {
    }
}
