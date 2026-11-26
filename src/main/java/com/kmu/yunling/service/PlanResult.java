package com.kmu.yunling.service;

import java.util.List;

/**
 * 一次行程规划的结果。
 *
 * content 是一段 Markdown 文本（Day1、Day2……），前端按纯文本渲染。
 * costYuan 是这次调用折合的人民币金额。
 */
public record PlanResult(
        String content,
        List<Citation> citations,
        boolean grounded,
        long latencyMs,
        double costYuan
) {
}
