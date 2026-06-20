package com.mqf.personalplanning.memory.domain;

import java.time.OffsetDateTime;

public record ExtractedActionDraft(String title, OffsetDateTime dueAt, boolean reminderIntent) {
}
