package com.kmu.yunling.service;

import com.kmu.yunling.entity.Conversation;
import com.kmu.yunling.entity.Document;
import com.kmu.yunling.entity.Message;
import com.kmu.yunling.repository.ConversationRepository;
import com.kmu.yunling.repository.MessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ChatService {

    private static final String SYSTEM_PROMPT = """
            你是「云岭智游」的云南文旅助手。
            请严格遵守以下规则：
            1. 只根据用户消息里提供的【参考资料】回答，不要使用资料以外的知识。
            2. 如果参考资料里找不到答案，直接说「我的资料里暂时没有这方面的信息」，不要猜测。
            3. 回答用中文，条理清晰，可以用短段落或列表。
            4. 不要编造价格、时间、电话等具体数字，除非资料里明确写了。
            """;

    private final LlmClient llmClient;
    private final RetrievalService retrievalService;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    public ChatService(LlmClient llmClient,
                       RetrievalService retrievalService,
                       ConversationRepository conversationRepository,
                       MessageRepository messageRepository) {
        this.llmClient = llmClient;
        this.retrievalService = retrievalService;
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

        List<ScoredDocument> hits = retrievalService.search(question);
        List<Citation> citations = toCitations(hits);
        String userPrompt = buildUserPrompt(hits, question);

        long start = System.currentTimeMillis();
        String answer = llmClient.chat(SYSTEM_PROMPT, userPrompt);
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
                question, answer, latency, citations);
    }

    private String buildUserPrompt(List<ScoredDocument> hits, String question) {

        StringBuilder sb = new StringBuilder();

        if (hits.isEmpty()) {
            sb.append("【参考资料】\n（没有检索到相关资料）\n\n");
        } else {
            sb.append("【参考资料】\n");
            int index = 1;
            for (ScoredDocument hit : hits) {
                Document doc = hit.document();
                sb.append("资料").append(index++)
                        .append("《").append(doc.getTitle()).append("》");
                if (doc.getRegion() != null && !doc.getRegion().isBlank()) {
                    sb.append("（").append(doc.getRegion()).append("）");
                }
                sb.append("：\n")
                        .append(truncate(doc.getContent(), 600))
                        .append("\n\n");
            }
        }

        sb.append("【用户问题】\n").append(question);
        return sb.toString();
    }

    private List<Citation> toCitations(List<ScoredDocument> hits) {
        List<Citation> list = new ArrayList<>();
        for (ScoredDocument hit : hits) {
            Document doc = hit.document();
            list.add(new Citation(
                    doc.getId(),
                    doc.getTitle(),
                    doc.getCategory(),
                    hit.score(),
                    truncate(doc.getContent(), 120)
            ));
        }
        return list;
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }

    private String buildTitle(String question) {
        String q = question == null ? "" : question.trim();
        if (q.isEmpty()) {
            return "新会话";
        }
        return q.length() <= 20 ? q : q.substring(0, 20) + "…";
    }
}