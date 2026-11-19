package com.kmu.yunling.service;

public record Citation(
        Long docId,
        String title,
        String category,
        int score,
        String snippet
) {
}