package com.kmu.yunling.service;

import java.util.List;

/**
 * 一次对话的结果。
 *
 * grounded 含义：
 *   true  —— 回答基于本地知识库，每条都能追溯出处
 *   false —— 知识库没命中，回答来自模型通用知识，未经核实
 *
 * costYuan 是这次调用折合的人民币金额，由 LlmClient 按 token 用量算出来。
 */
public record ChatResult(
        Long conversationId,
        String title,
        String question,
        String answer,
        long latencyMs,
        List<Citation> citations,
        boolean grounded,
        double costYuan
) {
}
