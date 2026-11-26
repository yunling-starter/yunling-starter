package com.kmu.yunling.service;

import com.kmu.yunling.entity.Document;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 行程规划服务。
 *
 * 和「问答」的区别：
 *   问答是检索一次、答一句。
 *   行程规划是**检索多次、把多篇资料组合成一个有时序的方案**。
 *
 * 所以这里没有直接用 search(question)，
 * 而是拆成多个查询分别检索再去重合并 —— 因为一份行程要覆盖景点、交通、美食好几类内容，
 * 单个问题检索出来的 3 篇不够用。
 */
@Service
public class PlanService {

    /** 最多喂给模型几篇资料。太多会稀释提示词，也拉高成本。 */
    private static final int MAX_DOCS = 6;

    /** 每篇资料截断到多少字。 */
    private static final int MAX_CHARS_PER_DOC = 500;

    private static final String SYSTEM_PROMPT = """
            你是「云岭智游」的云南行程规划师，帮用户把一次云南旅行排成按天可执行的日程。
            请严格遵守：
            1. 优先使用【参考资料】里出现的地点，每个地点后面用（资料N）标注来源编号。
            2. 资料里没有的地点不要凭空安排；确实必须补充时，写明「（常识补充，未经资料核实）」。
            3. 不要编造票价、班次、营业时间、距离和车程，除非资料里明确写了。
            4. 考虑地理顺序：同一天不要安排相距很远的两个片区，避免来回折腾。
            5. 按下面的 Markdown 格式输出：

            ## Day 1 · 一句话主题
            - **上午**：地点 —— 一句话说明（资料1）
            - **下午**：地点 —— 一句话说明
            - **晚上**：地点 —— 一句话说明
            > 当天提示：一句话

            ## Day 2 · ……
            （按天数继续）

            ## 预算与注意事项
            - 三到五条要点

            6. 如果用户给了同行人（比如带父母、带孩子），要在节奏和强度上做调整。
            """;

    private static final String SYSTEM_PROMPT_FALLBACK = """
            你是「云岭智游」的云南行程规划师。
            本地资料库里没有检索到与这次行程相关的内容，你只能依靠通用知识来排。
            请严格遵守：
            1. 开头第一句必须声明：本次行程未参考本地资料库，内容未经核实，请以官方信息为准。
            2. 涉及票价、班次、开放时间时，必须提醒「以官方最新公告为准」。
            3. 不要编造具体数字，不确定就说不确定。
            4. 输出 Markdown，按 Day 1、Day 2…… 逐天排列，最后给「预算与注意事项」。
            """;

    public static final String NOTICE_GROUNDED =
            "本次行程基于本地知识库编排，括号里的编号对应下方参考资料。";
    public static final String NOTICE_FALLBACK =
            "本次行程未参考本地资料库，内容来自模型通用知识，请以官方信息为准。";

    private final LlmClient llmClient;
    private final RetrievalService retrievalService;

    public PlanService(LlmClient llmClient, RetrievalService retrievalService) {
        this.llmClient = llmClient;
        this.retrievalService = retrievalService;
    }

    public PlanResult plan(PlanRequest req) {

        List<ScoredDocument> docs = collectDocuments(req);
        List<Citation> citations = toCitations(docs);
        boolean grounded = !docs.isEmpty();

        String systemPrompt = grounded ? SYSTEM_PROMPT : SYSTEM_PROMPT_FALLBACK;
        String userPrompt = buildUserPrompt(req, docs);

        long start = System.currentTimeMillis();
        LlmReply reply = llmClient.chat(systemPrompt, userPrompt);
        long latency = System.currentTimeMillis() - start;

        return new PlanResult(reply.content(), citations, grounded, latency, reply.costYuan());
    }

    /**
     * 用多个关键词分别检索，去重合并。
     *
     * 为什么要拆成多个查询？
     *   如果把「丽江 玉龙雪山 丽江古城 交通」整句丢进去，
     *   二字词会被摊平，反而每篇得分都偏低，触发阈值过滤后什么都剩不下。
     *   拆开分别查，每个主题都能捞到自己的那篇。
     */
    private List<ScoredDocument> collectDocuments(PlanRequest req) {

        Set<String> queries = new LinkedHashSet<>();

        addIfPresent(queries, req.startCity());
        addIfPresent(queries, req.interests());
        addIfPresent(queries, req.mustVisit());

        // 必去地点逐个再查一遍，避免被整句稀释
        if (req.mustVisit() != null && !req.mustVisit().isBlank()) {
            for (String part : req.mustVisit().split("[,，、;；\\s]+")) {
                addIfPresent(queries, part);
            }
        }

        // 交通和美食是任何行程都绕不开的两块
        if (req.startCity() != null && !req.startCity().isBlank()) {
            queries.add(req.startCity().trim() + "交通");
        }
        queries.add("云南美食");

        List<ScoredDocument> merged = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();

        for (String query : queries) {
            for (ScoredDocument hit : retrievalService.search(query)) {
                Long id = hit.document().getId();
                if (id != null && seen.add(id)) {
                    merged.add(hit);
                }
                if (merged.size() >= MAX_DOCS) {
                    return merged;
                }
            }
        }
        return merged;
    }

    private void addIfPresent(Set<String> set, String value) {
        if (value != null && !value.isBlank()) {
            set.add(value.trim());
        }
    }

    private String buildUserPrompt(PlanRequest req, List<ScoredDocument> docs) {

        StringBuilder sb = new StringBuilder();

        sb.append("【参考资料】\n");
        if (docs.isEmpty()) {
            sb.append("（没有检索到相关资料）\n\n");
        } else {
            int index = 1;
            for (ScoredDocument hit : docs) {
                Document doc = hit.document();
                sb.append("资料").append(index++).append("《").append(doc.getTitle()).append("》");
                if (doc.getRegion() != null && !doc.getRegion().isBlank()) {
                    sb.append("（").append(doc.getRegion()).append("）");
                }
                sb.append("：\n").append(truncate(doc.getContent(), MAX_CHARS_PER_DOC)).append("\n\n");
            }
        }

        sb.append("【行程需求】\n");
        sb.append("- 天数：").append(req.days()).append(" 天\n");
        sb.append("- 出发/落脚城市：").append(safe(req.startCity(), "未指定")).append("\n");
        sb.append("- 预算：").append(req.budget() == null ? "未指定" : req.budget() + " 元").append("\n");
        sb.append("- 同行人：").append(safe(req.companions(), "未指定")).append("\n");
        sb.append("- 兴趣偏好：").append(safe(req.interests(), "未指定")).append("\n");
        sb.append("- 必去地点：").append(safe(req.mustVisit(), "未指定")).append("\n\n");
        sb.append("请按系统消息里的格式，输出一份 ").append(req.days()).append(" 天的行程。");

        return sb.toString();
    }

    private List<Citation> toCitations(List<ScoredDocument> docs) {
        List<Citation> list = new ArrayList<>();
        for (ScoredDocument hit : docs) {
            Document doc = hit.document();
            list.add(new Citation(doc.getId(), doc.getTitle(), doc.getCategory(),
                    hit.score(), truncate(doc.getContent(), 120), doc.getSourceNote()));
        }
        return list;
    }

    private String safe(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }
}
