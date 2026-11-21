package com.kmu.yunling.service;

import java.util.List;

public record ChatResult(
        Long conversationId,
        String title,
        String question,
        String answer,
        long latencyMs,
        List<Citation> citations,
        boolean grounded
) {
}