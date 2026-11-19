package com.kmu.yunling.service;

import com.kmu.yunling.entity.Document;

public record ScoredDocument(Document document, int score) {
}