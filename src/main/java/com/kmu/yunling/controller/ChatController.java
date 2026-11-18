package com.kmu.yunling.controller;

import com.kmu.yunling.service.LlmClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ChatController {

    private final LlmClient llmClient;

    public ChatController(LlmClient llmClient) {
        this.llmClient = llmClient;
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

        String answer = llmClient.chat(question);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("question", question);
        resp.put("answer", answer);
        resp.put("citations", List.of());
        resp.put("latencyMs", System.currentTimeMillis() - start);
        resp.put("costYuan", 0.0);
        return resp;
    }
}