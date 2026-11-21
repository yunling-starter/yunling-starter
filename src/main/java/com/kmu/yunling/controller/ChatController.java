package com.kmu.yunling.controller;

import com.kmu.yunling.service.ChatResult;
import com.kmu.yunling.service.ChatService;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/chat")
    public Map<String, Object> chat(@RequestBody Map<String, Object> body) {

        String question = body.get("question") == null
                ? "" : String.valueOf(body.get("question")).trim();

        if (question.isEmpty()) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", 400);
            err.put("message", "question 不能为空");
            return err;
        }

        Long conversationId = null;
        Object rawId = body.get("conversationId");
        if (rawId != null) {
            try {
                conversationId = Long.valueOf(String.valueOf(rawId).trim());
            } catch (NumberFormatException e) {
                Map<String, Object> err = new LinkedHashMap<>();
                err.put("code", 400);
                err.put("message", "conversationId 必须是数字");
                return err;
            }
        }

        try {
            ChatResult result = chatService.chat(conversationId, question);

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("conversationId", result.conversationId());
            resp.put("title", result.title());
            resp.put("question", result.question());
            resp.put("answer", result.answer());
            resp.put("citations", result.citations());
            resp.put("grounded", result.grounded());
            resp.put("notice", result.grounded()
                    ? ChatService.NOTICE_GROUNDED
                    : ChatService.NOTICE_FALLBACK);// 原来写死成 List.of()
            resp.put("latencyMs", result.latencyMs());
            resp.put("costYuan", 0.0);
            return resp;

        } catch (IllegalArgumentException e) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", 404);
            err.put("message", e.getMessage());
            return err;
        }
    }
}