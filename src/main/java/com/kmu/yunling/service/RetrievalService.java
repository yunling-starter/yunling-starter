package com.kmu.yunling.service;

import com.kmu.yunling.entity.Document;
import com.kmu.yunling.repository.DocumentRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 检索服务 —— 从知识库里找出和问题最相关的几篇文档。
 *
 * 【打分规则】把问题切成相邻二字词，逐篇累加：
 *     命中标题   +3
 *     命中正文   +1
 *     命中分类   +2
 * 然后按「最高分 × 70%」卡一刀，把凑数的挡掉，最后取前 3 篇。
 *
 * 【已知局限】—— 这些不是 bug，是关键词检索的天花板，也是 M4 对比实验的素材：
 *   1. 同义词不匹配：搜「好吃」找不到写着「饮食」的文档
 *      → 本版用「查询扩展」补一部分
 *   2. 常用词误召回：搜「哈尔滨」时「世界」命中了丽江和石林
 *      → 本版用「相对阈值」挡掉
 *   3. 语义不理解：搜「高原反应」找不到写着「海拔高」的文档
 *      → 只能靠向量检索，留到寒假做
 */
@Service
public class RetrievalService {

    /** 最多返回几篇。这是上限不是目标 —— 宁可少给，不可给错。 */
    private static final int TOP_K = 3;

    private static final int TITLE_WEIGHT = 3;
    private static final int CONTENT_WEIGHT = 1;
    private static final int CATEGORY_WEIGHT = 2;

    /** 绝对下限：总分低于此值直接判为不相关。 */
    private static final int MIN_SCORE = 3;

    /** 相对阈值：只保留达到「最高分 × 70%」的结果。 */
    private static final double RELATIVE_THRESHOLD = 0.7;

    /**
     * 停用词：这些二字组合没有区分度。
     *
     * 注意：Set.of 不允许重复元素，写重了会在类加载时直接抛
     * IllegalArgumentException: duplicate element。这是它和 new HashSet<>() 的区别。
     */
    private static final Set<String> STOP_GRAMS = Set.of(
            "什么", "怎么", "哪些", "如何", "可以", "请问", "一下", "我想", "想去",
            "有没", "没有", "是不", "不是", "这个", "那个", "我们", "你们", "他们",
            "一个", "推荐", "介绍", "告诉", "知道", "帮我", "能否", "是否"
    );

    /**
     * 查询扩展：口语说法 → 文档里的正式说法。
     *
     * 这叫 query expansion。用户问「有什么好吃的」，文档标题却是「特色美食」，
     * 光靠字面永远对不上。加一层映射就能救回来。
     * 彻底方案是向量检索（比语义不比字面），寒假做。
     */
    private static final Map<String, String> QUERY_EXPANSION = Map.ofEntries(
            Map.entry("好吃", "美食"),
            Map.entry("小吃", "美食"),
            Map.entry("吃的", "美食"),
            Map.entry("米线", "美食"),
            Map.entry("怎么去", "交通"),
            Map.entry("怎么从", "交通"),
            Map.entry("怎么到", "交通"),
            Map.entry("如何去", "交通"),
            Map.entry("自驾", "交通"),
            Map.entry("动车", "交通"),
            Map.entry("火车", "交通"),
            Map.entry("飞机", "交通")
    );

    private final DocumentRepository documentRepository;

    public RetrievalService(DocumentRepository documentRepository) {
        this.documentRepository = documentRepository;
    }

    /**
     * 检索入口。找不到相关内容时返回空列表 ——
     * 上层要能区分「没检索到」和「检索到了但模型答不好」。
     */
    public List<ScoredDocument> search(String question) {

        if (question == null || question.isBlank()) {
            return List.of();
        }

        // 1. 切词 + 查询扩展
        Set<String> grams = new LinkedHashSet<>(cutGrams(question));
        for (Map.Entry<String, String> entry : QUERY_EXPANSION.entrySet()) {
            if (question.contains(entry.getKey())) {
                grams.add(entry.getValue());
            }
        }
        if (grams.isEmpty()) {
            return List.of();
        }

        // 2. 逐篇打分（标题、正文、分类分别计分，不做 else-if）
        List<ScoredDocument> scored = new ArrayList<>();
        for (Document doc : documentRepository.findAll()) {
            String title = nullToEmpty(doc.getTitle());
            String content = nullToEmpty(doc.getContent());
            String category = nullToEmpty(doc.getCategory());

            int score = 0;
            for (String gram : grams) {
                if (title.contains(gram)) {
                    score += TITLE_WEIGHT;
                }
                if (category.contains(gram)) {
                    score += CATEGORY_WEIGHT;
                }
                if (content.contains(gram)) {
                    score += CONTENT_WEIGHT;
                }
            }

            if (score > 0) {
                scored.add(new ScoredDocument(doc, score));
            }
        }
        if (scored.isEmpty()) {
            return List.of();
        }

        // 3. 排序。List.sort 是稳定排序，同分时保持数据库原始顺序，结果可复现
        scored.sort(Comparator.comparingInt(ScoredDocument::score).reversed());

        // 4. 相对阈值过滤
        int topScore = scored.get(0).score();
        int threshold = Math.max(MIN_SCORE, (int) Math.ceil(topScore * RELATIVE_THRESHOLD));

        List<ScoredDocument> result = new ArrayList<>();
        for (ScoredDocument item : scored) {
            if (item.score() < threshold) {
                break;
            }
            result.add(item);
            if (result.size() >= TOP_K) {
                break;
            }
        }
        return result;
    }

    /**
     * 切成相邻二字组合，去掉标点和停用词。
     *
     * "大理古城有什么好玩的"
     *   → 大理、理古、古城、城有、有什、什么、么好、好玩、玩的
     *   → 去掉「什么」后剩 8 个
     */
    private List<String> cutGrams(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        // \p{P} 标点、\p{S} 符号、\s 空白 —— 连中文标点一起清掉
        String cleaned = text.replaceAll("[\\p{P}\\p{S}\\s]", "");
        List<String> result = new ArrayList<>();

        for (int i = 0; i + 1 < cleaned.length(); i++) {
            String gram = cleaned.substring(i, i + 2);
            if (!STOP_GRAMS.contains(gram)) {
                result.add(gram);
            }
        }
        return result;
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
