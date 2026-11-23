package com.kmu.yunling.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 大模型客户端。
 *
 * 这一版新增 chatWithHistory：支持带历史对话的调用。
 *
 * 大模型的 messages 数组长这样：
 *   [ {role:system,   content:"你是……"},
 *     {role:user,     content:"大理怎么玩"},
 *     {role:assistant,content:"大理可以……"},
 *     {role:user,     content:"那住宿呢"} ]      ← 模型看到前面两轮，才知道"那"指大理
 *
 * 没有历史时，模型每一轮都是「失忆」的 —— 这也是之前「多轮是假的」的原因。
 */
@Service
public class LlmClient {

    private static final Logger log = LoggerFactory.getLogger(LlmClient.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final Duration timeout;

    public LlmClient(ObjectMapper objectMapper,
                     @Value("${llm.api-key:}") String apiKey,
                     @Value("${llm.base-url:https://api.deepseek.com}") String baseUrl,
                     @Value("${llm.model:deepseek-chat}") String model,
                     @Value("${llm.timeout-seconds:60}") int timeoutSeconds) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.model = model;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /** 最简形式：只发一个问题，不设系统提示词，不带历史。 */
    public String chat(String question) {
        return chatWithHistory(null, List.of(), question);
    }

    /** 带系统提示词、不带历史。行程规划用它。 */
    public String chat(String systemPrompt, String userPrompt) {
        return chatWithHistory(systemPrompt, List.of(), userPrompt);
    }

    /**
     * 完整形式：系统提示词 + 历史对话 + 当前问题。
     *
     * @param systemPrompt 规则和角色，可以是 null
     * @param history      历史消息（已经按时间正序排好），不传就传 List.of()
     * @param userPrompt   当前这条用户消息（已经拼上检索到的资料）
     */
    public String chatWithHistory(String systemPrompt,
                                  List<Map<String, String>> history,
                                  String userPrompt) {

        List<Map<String, String>> messages = new ArrayList<>();

        if (systemPrompt != null && !systemPrompt.isBlank()) {
            messages.add(Map.of("role", "system", "content", systemPrompt));
        }
        if (history != null) {
            messages.addAll(history);
        }
        messages.add(Map.of("role", "user", "content", userPrompt));

        return send(messages);
    }

    /** 真正发 HTTP 请求的地方。上面三个方法最终都走这里。 */
    private String send(List<Map<String, String>> messages) {

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("DEEPSEEK_API_KEY 未设置");
            return "【配置缺失】没有读到环境变量 DEEPSEEK_API_KEY。设置后需要重启 IDEA 才生效。";
        }

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", model);
            payload.put("messages", messages);
            payload.put("stream", false);
            payload.put("temperature", 0.3);   // 越低越保守，减少编造

            String json = objectMapper.writeValueAsString(payload);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .timeout(timeout)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> resp = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (resp.statusCode() != 200) {
                log.error("LLM 调用失败 status={} body={}", resp.statusCode(), resp.body());
                return "【模型调用失败】HTTP " + resp.statusCode() + "，原因见后端控制台日志。";
            }

            JsonNode root = objectMapper.readTree(resp.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            return content.isBlank() ? "（模型返回了空内容）" : content;

        } catch (java.net.http.HttpTimeoutException e) {
            log.error("LLM 调用超时", e);
            return "【模型调用超时】超过 " + timeout.toSeconds() + " 秒没有返回，稍后重试。";
        } catch (Exception e) {
            log.error("LLM 调用异常", e);
            return "【模型调用异常】" + e.getClass().getSimpleName() + "，详情见后端日志。";
        }
    }
}
