package com.mqf.personalplanning.memory.service;

import com.mqf.personalplanning.ai.EmbeddingPort;
import com.mqf.personalplanning.common.api.ApiException;
import com.mqf.personalplanning.common.api.ErrorCode;
import com.mqf.personalplanning.common.time.AppClock;
import com.mqf.personalplanning.memory.domain.EmbeddingStatus;
import com.mqf.personalplanning.memory.model.MemoryRecord;
import com.mqf.personalplanning.memory.repository.MemoryEmbeddingRepository;
import com.mqf.personalplanning.memory.repository.MemoryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.BeanFactoryUtils;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.time.Clock;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "app.ai.embedding.enabled", havingValue = "true")
@Conditional(PgvectorEmbeddingApplicationService.NoOtherEmbeddingApplicationServiceCondition.class)
public class PgvectorEmbeddingApplicationService implements EmbeddingApplicationService {

    private final MemoryRepository memoryRepository;
    private final MemoryEmbeddingRepository memoryEmbeddingRepository;
    private final EmbeddingPort embeddingPort;
    private final int dimensions;
    private final String model;
    private final Clock clock;

    public PgvectorEmbeddingApplicationService(
            MemoryRepository memoryRepository,
            MemoryEmbeddingRepository memoryEmbeddingRepository,
            EmbeddingPort embeddingPort,
            @Value("${app.ai.embedding.dimensions}") int dimensions,
            @Value("${app.ai.embedding.model:${spring.ai.openai.embedding.options.model:text-embedding-3-small}}") String model,
            Clock clock
    ) {
        this.memoryRepository = memoryRepository;
        this.memoryEmbeddingRepository = memoryEmbeddingRepository;
        this.embeddingPort = embeddingPort;
        this.dimensions = dimensions;
        this.model = model;
        this.clock = clock;
    }

    @Override
    public void generateForMemory(UUID userId, UUID memoryRecordId) {
        MemoryRecord record = memoryRepository.findDetail(userId, memoryRecordId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND, "Memory not found"))
                .record();

        float[] vector;
        try {
            vector = embeddingPort.embed(embeddingText(record));
        } catch (RuntimeException exception) {
            memoryRepository.updateEmbeddingStatus(userId, memoryRecordId, EmbeddingStatus.RETRYABLE_FAILED);
            return;
        }

        if (vector == null) {
            memoryRepository.updateEmbeddingStatus(userId, memoryRecordId, EmbeddingStatus.RETRYABLE_FAILED);
            return;
        }

        if (vector.length != dimensions) {
            memoryRepository.updateEmbeddingStatus(userId, memoryRecordId, EmbeddingStatus.FAILED);
            throw new ApiException(
                    ErrorCode.EMBEDDING_FAILED,
                    HttpStatus.BAD_GATEWAY,
                    "embedding dimension mismatch"
            );
        }

        try {
            memoryEmbeddingRepository.insert(userId, memoryRecordId, vector, model, AppClock.now(clock));
        } catch (RuntimeException exception) {
            memoryRepository.updateEmbeddingStatus(userId, memoryRecordId, EmbeddingStatus.RETRYABLE_FAILED);
            return;
        }

        memoryRepository.updateEmbeddingStatus(userId, memoryRecordId, EmbeddingStatus.COMPLETED);
    }

    private String embeddingText(MemoryRecord record) {
        return record.normalizedTitle() + "\n" + record.summary() + "\n" + record.rawText();
    }

    static class NoOtherEmbeddingApplicationServiceCondition implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            ConfigurableListableBeanFactory beanFactory = context.getBeanFactory();
            if (beanFactory == null) {
                return true;
            }

            String[] beanNames = BeanFactoryUtils.beanNamesForTypeIncludingAncestors(
                    beanFactory,
                    EmbeddingApplicationService.class,
                    true,
                    false
            );
            for (String beanName : beanNames) {
                if (!isPgvectorService(beanFactory, beanName)) {
                    return false;
                }
            }
            return true;
        }

        private boolean isPgvectorService(ConfigurableListableBeanFactory beanFactory, String beanName) {
            if (!beanFactory.containsBeanDefinition(beanName)) {
                return false;
            }

            BeanDefinition beanDefinition = beanFactory.getBeanDefinition(beanName);
            return PgvectorEmbeddingApplicationService.class.getName().equals(beanDefinition.getBeanClassName());
        }
    }
}
