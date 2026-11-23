package com.kmu.yunling.service;

import java.util.List;

/**
 * 一次行程规划的结果。
 *
 * content 是一段 Markdown 文本（Day1、Day2……），前端按纯文本渲染即可。
 *
 * 为什么不用结构化的 JSON（每天几个景点、几点到几点）？
 *   因为让模型稳定输出严格 JSON 很难，稍有偏差就解析失败。
 *   第一版先用 Markdown，跑通再说。等交互稳定了再升级成结构化数据。
 */
public record PlanResult(
        String content,
        List<Citation> citations,
        boolean grounded,
        long latencyMs
) {
}
