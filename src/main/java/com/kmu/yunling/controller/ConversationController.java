package com.kmu.yunling.controller;

import com.kmu.yunling.entity.Conversation;
import com.kmu.yunling.entity.Message;
import com.kmu.yunling.repository.ConversationRepository;
import com.kmu.yunling.repository.MessageRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ConversationController {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    public ConversationController(ConversationRepository conversationRepository,
                                  MessageRepository messageRepository) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
    }

    @GetMapping("/conversations")
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Conversation c : conversationRepository.findAllByOrderByUpdatedAtDesc()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", c.getId());
            item.put("title", c.getTitle());
            item.put("createdAt", c.getCreatedAt());
            item.put("updatedAt", c.getUpdatedAt());
            result.add(item);
        }
        return result;
    }

    @GetMapping("/conversations/{id}/messages")
    public Map<String, Object> messages(@PathVariable Long id) {

        Map<String, Object> resp = new LinkedHashMap<>();

        Conversation conversation = conversationRepository.findById(id).orElse(null);
        if (conversation == null) {
            resp.put("code", 404);
            resp.put("message", "会话不存在：" + id);
            return resp;
        }

        List<Map<String, Object>> items = new ArrayList<>();
        for (Message m : messageRepository.findByConversationIdOrderByCreatedAtAscIdAsc(id)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", m.getId());
            item.put("role", m.getRole());
            item.put("content", m.getContent());
            item.put("latencyMs", m.getLatencyMs());
            item.put("createdAt", m.getCreatedAt());
            items.add(item);
        }

        resp.put("conversationId", conversation.getId());
        resp.put("title", conversation.getTitle());
        resp.put("messageCount", items.size());
        resp.put("messages", items);
        return resp;
    }
}