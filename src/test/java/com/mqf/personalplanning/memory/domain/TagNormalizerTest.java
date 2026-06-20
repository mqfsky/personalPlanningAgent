package com.mqf.personalplanning.memory.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TagNormalizerTest {

    @Test
    void normalizesDeduplicatesAndCapsTags() {
        TagNormalizer normalizer = new TagNormalizer(3);

        List<NormalizedTag> tags = normalizer.normalize(List.of(
                " RAG ",
                "rag",
                "面试 准备",
                "Project",
                "project"
        ));

        assertThat(tags).extracting(NormalizedTag::name)
                .containsExactly("RAG", "面试 准备", "Project");
        assertThat(tags).extracting(NormalizedTag::normalizedName)
                .containsExactly("rag", "面试-准备", "project");
    }
}
