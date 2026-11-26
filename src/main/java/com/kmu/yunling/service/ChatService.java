package com.kmu.yunling.service;

import com.kmu.yunling.entity.Conversation;
import com.kmu.yunling.entity.Document;
import com.kmu.yunling.entity.Message;
import com.kmu.yunling.repository.ConversationRepository;
import com.kmu.yunling.repository.MessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 对话业务逻辑。
 *
 * 【这一版的两个变化】
 *
 * 1. 真正接上了多轮对话
 *    以前：每次只把当前问题发给模型，模型看不到上文，追问「那住宿呢」完全不知道在问哪。
 *    现在：把该会话最近 3 轮（6 条消息）一起带上，模型才能理解「那」「这个」指的是什么。
 *
 * 2. 仍然保留「两条回答路径」
 *    知识库命中 → 只用资料回答，带引用（grounded = true）
 *    知识库未命中 → 用通用知识回答，但明确标注未核实（grounded = false）
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    /** 最多带几轮历史。3 轮 = 6 条消息，够理解语境，又不至于把提示词撑爆。 */
    private static final int MAX_HISTORY_ROUNDS = 3;

    /** 历史消息每条最多保留多少字。模型的回答可能上千字，全带上会浪费 token。 */
    private static final int MAX_HISTORY_CHARS = 300;

    /** 问题短于这个长度，就认为它是追问，检索时要把上一轮的问题拼进来。 */
    private static final int MAX_SHORT_QUESTION_CHARS = 10;

    /** 路径 A 的系统提示词：严格基于资料。 */
    private static final String SYSTEM_PROMPT_GROUNDED = """
            你是「云岭智游」的云南文旅助手。
            请严格遵守以下规则：
            1. 只根据用户消息里提供的【参考资料】回答，不要使用资料以外的知识。
            2. 如果参考资料里找不到答案，直接说「我的资料里暂时没有这方面的信息」，不要猜测。
            3. 回答用中文，条理清晰，可以用短段落或列表。
            4. 不要编造价格、时间、电话等具体数字，除非资料里明确写了。
            5. 如果用户的问题是对上文的追问（比如「那住宿呢」），要结合前面的对话理解他的意图。
            """;

    /** 路径 B 的系统提示词：允许用通用知识，但必须自曝来源。 */
    private static final String SYSTEM_PROMPT_FALLBACK = """
            你是「云岭智游」的云南文旅助手。
            本地资料库里没有找到与这个问题相关的资料，所以你需要用通用知识来回答。
            请遵守以下规则：
            1. 回答开头**必须**先用一句话声明：以下内容来自公开知识，未经本地资料核实。
            2. 涉及价格、开放时间、电话、班次等具体信息时，必须提醒「请以官方最新公告为准」。
            3. 不确定的事情要明说不确定，绝对不要编造具体的数字和名称。
            4. 回答用中文，尽量具体、可执行。
            5. 如果用户是对上文的追问，要结合前面的对话理解他的意图。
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

        // ---------- 1. 找到或新建会话 ----------
        Conversation conversation;
        if (conversationId == null) {
            conversation = new Conversation();
            conversation.setTitle(buildTitle(question));
            conversation = conversationRepository.save(conversation);
        } else {
            conversation = conversationRepository.findById(conversationId)
                    .orElseThrow(() -> new IllegalArgumentException("会话不存在：" + conversationId));
        }

        // ---------- 2. 先读历史 ----------
        // 必须在保存当前问题之前读，否则当前问题会被当成「历史」重复发一遍。
        List<Map<String, String>> history = loadHistory(conversation.getId());
        log.debug("会话 {} 携带 {} 条历史消息（上限 {} 轮）",
                conversation.getId(), history.size(), MAX_HISTORY_ROUNDS);

        // ---------- 3. 存当前问题 ----------
        Message userMessage = new Message();
        userMessage.setConversationId(conversation.getId());
        userMessage.setRole("user");
        userMessage.setContent(question);
        messageRepository.save(userMessage);

        // ---------- 4. 检索知识库 ----------
        // 关键：追问句（「那住宿呢」）本身太短，直接检索什么都匹配不到。
        // 所以要把上一轮的问题拼进来，让检索知道「在问什么主题」。
        String retrievalQuery = buildRetrievalQuery(history, question);
        List<ScoredDocument> hits = retrievalService.search(retrievalQuery);
        boolean grounded = !hits.isEmpty();
        List<Citation> citations = grounded ? toCitations(hits) : List.of();

        // ---------- 5. 拼提示词，调模型（带上历史） ----------
        long start = System.currentTimeMillis();
        LlmReply reply;
        if (grounded) {
            reply = llmClient.chatWithHistory(
                    SYSTEM_PROMPT_GROUNDED, history, buildUserPrompt(hits, question));
        } else {
            reply = llmClient.chatWithHistory(
                    SYSTEM_PROMPT_FALLBACK, history, question);
        }
        long latency = System.currentTimeMillis() - start;
        String answer = reply.content();

        // ---------- 6. 存模型的回答 ----------
        Message assistantMessage = new Message();
        assistantMessage.setConversationId(conversation.getId());
        assistantMessage.setRole("assistant");
        assistantMessage.setContent(answer);
        assistantMessage.setLatencyMs((int) latency);
        assistantMessage.setCostYuan(java.math.BigDecimal.valueOf(reply.costYuan()));
        messageRepository.save(assistantMessage);

        // ---------- 7. 更新会话活跃时间 ----------
        conversation.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conversation);

        return new ChatResult(conversation.getId(), conversation.getTitle(),
                question, answer, latency, citations, grounded, reply.costYuan());
    }

    /**
     * 读取最近的对话历史，转成模型需要的 messages 片段。
     *
     * 三个细节：
     *   1. 数据库查出来是倒序（最新的在前），要翻回正序传给模型
     *   2. 跳过错误提示文本（以「【」开头或「（模型返回了」），
     *      否则模型会把上一次的报错当成自己说过的话
     *   3. 每条历史截断到 MAX_HISTORY_CHARS，控制 token 消耗
     */
    /**
     * 构造检索用的查询语句。
     *
     * 问题在于：多轮对话里的追问往往很短 ——「那住宿呢」「晚上去哪」。
     * 这几个字单独拿去检索，几乎匹配不到任何文档（二字词太少，也没有主题词）。
     * 结果就是：明明上一轮聊的是大理，这一轮却掉进了「资料里没有」。
     *
     * 做法：如果当前问题很短（10 个字以内），就把上一条用户消息拼前面一起检索。
     * 长问题一般自己说清了主题，不需要拼，拼了反而会引入上一轮的噪声。
     */
    private String buildRetrievalQuery(List<Map<String, String>> history, String question) {

        if (question.length() > MAX_SHORT_QUESTION_CHARS) {
            return question;
        }

        String previousUserMessage = "";
        for (int i = history.size() - 1; i >= 0; i--) {
            Map<String, String> item = history.get(i);
            if ("user".equals(item.get("role"))) {
                previousUserMessage = item.getOrDefault("content", "");
                break;
            }
        }

        if (previousUserMessage == null || previousUserMessage.isBlank()) {
            return question;
        }
        return previousUserMessage + " " + question;
    }

    private List<Map<String, String>> loadHistory(Long conversationId) {

        List<Message> recent = messageRepository
                .findTop6ByConversationIdOrderByIdDesc(conversationId);
        Collections.reverse(recent);

        List<Map<String, String>> history = new ArrayList<>();

        for (Message message : recent) {
            String content = message.getContent();
            if (content == null || content.isBlank()) {
                continue;
            }
            if (content.startsWith("【") || content.startsWith("（模型返回了")) {
                continue;
            }
            String role = message.getRole();
            if (role == null || role.isBlank()) {
                continue;
            }
            history.add(Map.of(
                    "role", role,
                    "content", truncate(content, MAX_HISTORY_CHARS)
            ));
        }
        return history;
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
            sb.append("：\n")
                    .append(truncate(doc.getContent(), 600))
                    .append("\n\n");
        }

        sb.append("【用户问题】\n").append(question);
        return sb.toString();
    }

    private List<Citation> toCitations(List<ScoredDocument> hits) {
        List<Citation> list = new ArrayList<>();
        for (ScoredDocument hit : hits) {
            Document doc = hit.document();
            list.add(new Citation(doc.getId(), doc.getTitle(), doc.getCategory(),
                    hit.score(), truncate(doc.getContent(), 120), doc.getSourceNote()));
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
