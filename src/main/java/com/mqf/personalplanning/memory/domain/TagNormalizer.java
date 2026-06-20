package com.mqf.personalplanning.memory.domain;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public class TagNormalizer {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final int maxTags;

    public TagNormalizer(int maxTags) {
        this.maxTags = Math.max(0, maxTags);
    }

    public List<NormalizedTag> normalize(List<String> rawTags) {
        if (rawTags == null || maxTags == 0) {
            return List.of();
        }

        List<NormalizedTag> normalizedTags = new ArrayList<>();
        Set<String> seenNormalizedNames = new LinkedHashSet<>();

        for (String rawTag : rawTags) {
            String displayName = normalizeDisplayName(rawTag);
            if (displayName.isBlank()) {
                continue;
            }

            String normalizedName = displayName.toLowerCase(Locale.ROOT).replace(" ", "-");
            if (!seenNormalizedNames.add(normalizedName)) {
                continue;
            }

            normalizedTags.add(new NormalizedTag(displayName, normalizedName));
            if (normalizedTags.size() >= maxTags) {
                break;
            }
        }

        return List.copyOf(normalizedTags);
    }

    private String normalizeDisplayName(String rawTag) {
        if (rawTag == null) {
            return "";
        }
        String normalized = Normalizer.normalize(rawTag, Normalizer.Form.NFKC).trim();
        return WHITESPACE.matcher(normalized).replaceAll(" ");
    }
}
