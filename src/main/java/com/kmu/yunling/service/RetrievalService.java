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

@Service
public class RetrievalService {

    private static final int TOP_K = 3;

    private static final int TITLE_WEIGHT = 3;
    private static final int CONTENT_WEIGHT = 1;
    private static final int CATEGORY_WEIGHT = 2;

    private static final int MIN_SCORE = 3;

    private static final double RELATIVE_THRESHOLD = 0.7;

    private static final Set<String> STOP_GRAMS = Set.of(
            "什么", "怎么", "哪些", "如何", "可以", "请问", "一下", "我想", "想去",
            "有没", "没有", "是不", "不是", "这个", "那个", "我们", "你们", "他们",
            "一个", "推荐", "介绍", "告诉", "知道", "帮我", "能否", "是否"
    );

    private static final Map<String, String> QUERY_EXPANSION = Map.ofEntries(
            Map.entry("好吃", "美食"),
            Map.entry("小吃", "美食"),
            Map.entry("吃的", "美食"),
            Map.entry("米线", "美食"),
            Map.entry("怎么去", "交通"),
            Map.entry("怎么从", "交通"),
            Map.entry("怎么到", "交通"),
            Map.entry("怎么走", "交通"),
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

    public List<ScoredDocument> search(String question) {

        if (question == null || question.isBlank()) {
            return List.of();
        }

        Set<String> grams = new LinkedHashSet<>(cutGrams(question));
        for (Map.Entry<String, String> entry : QUERY_EXPANSION.entrySet()) {
            if (question.contains(entry.getKey())) {
                grams.add(entry.getValue());
            }
        }
        if (grams.isEmpty()) {
            return List.of();
        }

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

        scored.sort(Comparator.comparingInt(ScoredDocument::score).reversed());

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

    private List<String> cutGrams(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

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