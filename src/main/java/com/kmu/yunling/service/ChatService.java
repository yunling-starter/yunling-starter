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

    private static final String SYSTEM_PROMPT_GROUNDED = """
            你是「云岭智游」的云南文旅助手。
            请严格遵守以下规则：
            1. 只根据用户消息里提供的【参考资料】回答，不要使用资料以外的知识。
            2. 如果参考资料里找不到答案，直接说「我的资料里暂时没有这方面的信息」，不要猜测。
            3. 回答用中文，条理清晰，可以用短段落或列表。
            4. 不要编造价格、时间、电话等具体数字，除非资料里明确写了。
            """;

    private static final String SYSTEM_PROMPT_FALLBACK = """
            你是「云岭智游」的云南文旅助手。
            本地资料库里没有找到与这个问题相关的资料，所以你需要用通用知识来回答。
            请遵守以下规则：
            1. 回答开头**必须**先用一句话声明：以下内容来自公开知识，未经本地资料核实。
            2. 涉及价格、开放时间、电话、班次等具体信息时，必须提醒「请以官方最新公告为准」。
            3. 不确定的事情要明说不确定，绝对不要编造具体的数字和名称。
            4. 回答用中文，尽量具体、可执行。
            """;

    public static final String NOTICE_FALLBACK =
            "此回答来自模型的通用知识，未经过本地资料核实，请以景区或官方渠道的最新信息为准。";

    public static final String NOTICE_GROUNDED =
            "此回答基于本地知识库生成，可通过 citations 追溯每一段的来源。";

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
        boolean grounded = !hits.isEmpty();
        List<Citation> citations = grounded ? toCitations(hits) : List.of();

        long start = System.currentTimeMillis();
        String answer;
        if (grounded) {
            answer = llmClient.chat(SYSTEM_PROMPT_GROUNDED, buildUserPrompt(hits, question));
        } else {
            answer = llmClient.chat(SYSTEM_PROMPT_FALLBACK, question);
        }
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
                question, answer, latency, citations, grounded);
    }

    private String buildUserPrompt(List<ScoredDocument> hits, String question) {
        StringBuilder sb = new StringBuilder();
        sb.append("【参考资料】\n");
        int index = 1;
        for (ScoredDocument hit : hits) {
            Document doc = hit.document();
            sb.append("资料").append(index++)
                    .append("《").append(doc.getTitle()).append("》");
            if (doc.getRegion() != null && !doc.getRegion().isBlank()) {
                sb.append("（").append(doc.getRegion()).append("）");
            }
            sb.append("：\n").append(truncate(doc.getContent(), 600)).append("\n\n");
        }
        sb.append("【用户问题】\n").append(question);
        return sb.toString();
    }

    private List<Citation> toCitations(List<ScoredDocument> hits) {
        List<Citation> list = new ArrayList<>();
        for (ScoredDocument hit : hits) {
            Document doc = hit.document();
            list.add(new Citation(doc.getId(), doc.getTitle(), doc.getCategory(),
                    hit.score(), truncate(doc.getContent(), 120)));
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