package com.kmu.yunling.service;

import com.kmu.yunling.entity.Document;

/**
 * 一条检索结果：某篇文档 + 它得了多少分。
 *
 * record 的访问方法是 scoredDocument.document()、scoredDocument.score()，
 * 注意没有 get 前缀 —— 这是 record 的约定。
 */
public record ScoredDocument(Document document, int score) {
}
