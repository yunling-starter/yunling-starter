package com.kmu.yunling.service;

import com.kmu.yunling.entity.Conversation;
import com.kmu.yunling.entity.Message;
import com.kmu.yunling.repository.ConversationRepository;
import com.kmu.yunling.repository.MessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class ChatService {

    private final LlmClient llmClient;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    public ChatService(LlmClient llmClient,
                       ConversationRepository conversationRepository,
                       MessageRepository messageRepository) {
        this.llmClient = llmClient;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
    }

    @Transactional
    public ChatResult chat(Long conversationId, String question) {

        Conversation conversation;
        if (conversationId == null) {
            conversation = new Conversation();
            conversation.setTitle(buildTitle(question));
            conversation = conversationRepository.save(conversation);
        } else {
            conversation = conversationRepository.findById(conversationId)
                    .orElseThrow(() -> new IllegalArgumentException("会话不存在：" + conversationId));
        }

        Message userMessage = new Message();
        userMessage.setConversationId(conversation.getId());
        userMessage.setRole("user");
        userMessage.setContent(question);
        messageRepository.save(userMessage);

        long start = System.currentTimeMillis();
        String answer = llmClient.chat(question);
        long latency = System.currentTimeMillis() - start;

        Message assistantMessage = new Message();
        assistantMessage.setConversationId(conversation.getId());
        assistantMessage.setRole("assistant");
        assistantMessage.setContent(answer);
        assistantMessage.setLatencyMs((int) latency);
        messageRepository.save(assistantMessage);

        conversation.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conversation);

        return new ChatResult(conversation.getId(), conversation.getTitle(),
                question, answer, latency);
    }

    private String buildTitle(String question) {
        String q = question == null ? "" : question.trim();
        if (q.isEmpty()) return "新会话";
        return q.length() <= 20 ? q : q.substring(0, 20) + "…";
    }
}