package com.kmu.yunling.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对话接口 —— 目前是「占位实现」。
 *
 * ============================================================
 * 这个类就是你的主战场。第 3 周之前，你要把它改造成：
 *
 *   POST /api/chat  {"question": "三天两夜大理怎么玩"}
 *   →
 *   {
 *     "question": "...",
 *     "answer":   "基于知识库生成的回答",
 *     "citations": [ {"docId": 12, "title": "大理古城游览指南", "score": 0.83} ],
 *     "costYuan": 0.0031,
 *     "latencyMs": 842
 *   }
 *
 * 改造顺序见 README 的八周清单：
 *   第 2 周：接真实大模型（替换 callLlm 的桩）
 *   第 3 周：接知识库检索，填上 citations
 *   第 4 周：加会话记忆、埋点计时与成本统计
 * ============================================================
 */
@RestController
@RequestMapping("/api")
public class ChatController {

    /** 占位回答：先让链路跑通，第 2 周替换成真实模型调用。 */
    private static final String PLACEHOLDER = "【占位回答】后端链路已通。下一步：在 callLlm() 里调用大模型。";

    /** 第 2 周要改的地方：这里会换成真正的 HTTP 调用。 */
    private String callLlm(String question) {
        return PLACEHOLDER + " 你的问题是：" + question;
    }

    @PostMapping("/chat")
    public Map<String, Object> chat(@RequestBody Map<String, String> body) {
        long start = System.currentTimeMillis();
        String question = body.getOrDefault("question", "").trim();

        if (question.isEmpty()) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", 400);
            err.put("message", "question 不能为空");
            return err;
        }

        String answer = callLlm(question);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("question", question);
        resp.put("answer", answer);
        resp.put("citations", List.of());          // 第 3 周：填上引用来源
        resp.put("latencyMs", System.currentTimeMillis() - start);
        resp.put("costYuan", 0.0);                 // 第 4 周：填上真实成本
        return resp;
    }
}
