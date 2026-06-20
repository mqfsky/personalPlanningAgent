package com.mqf.personalplanning.ai;

public interface ChatCompletionPort {
    String complete(String systemPrompt, String userPrompt);
}
