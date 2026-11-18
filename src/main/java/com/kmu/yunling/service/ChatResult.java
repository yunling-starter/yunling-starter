package com.kmu.yunling.service;

public record ChatResult(
        Long conversationId,
        String title,
        String question,
        String answer,
        long latencyMs
) {
}