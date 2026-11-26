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
 * 这一版新增：解析返回里的 usage，折算成本。
 *
 * DeepSeek 的响应里有一段：
 *   "usage": { "prompt_tokens": 812, "completion_tokens": 356, "total_tokens": 1168 }
 *
 * 以前我们只取了 choices[0].message.content，把 usage 丢掉了，
 * 所以 costYuan 永远是 0 —— 项目里能看到花钱，但算不出来花了多少。
 *
 * 单价写在 application.yml 里，不写死在代码里。原因：
 *   模型价格会调整，改配置就行，不用改代码重新打包。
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

    /** 输入单价，单位：元 / 百万 token。 */
    private final double inputPricePerMillion;

    /** 输出单价，单位：元 / 百万 token。 */
    private final double outputPricePerMillion;

    public LlmClient(ObjectMapper objectMapper,
                     @Value("${llm.api-key:}") String apiKey,
                     @Value("${llm.base-url:https://api.deepseek.com}") String baseUrl,
                     @Value("${llm.model:deepseek-chat}") String model,
                     @Value("${llm.timeout-seconds:60}") int timeoutSeconds,
                     @Value("${llm.price.input-per-million:0.5}") double inputPricePerMillion,
                     @Value("${llm.price.output-per-million:2.0}") double outputPricePerMillion) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.model = model;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.inputPricePerMillion = inputPricePerMillion;
        this.outputPricePerMillion = outputPricePerMillion;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /** 最简形式：只发一个问题，不设系统提示词，不带历史。 */
    public LlmReply chat(String question) {
        return chatWithHistory(null, List.of(), question);
    }

    /** 带系统提示词、不带历史。行程规划用它。 */
    public LlmReply chat(String systemPrompt, String userPrompt) {
        return chatWithHistory(systemPrompt, List.of(), userPrompt);
    }

    /** 完整形式：系统提示词 + 历史对话 + 当前问题。 */
    public LlmReply chatWithHistory(String systemPrompt,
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
    private LlmReply send(List<Map<String, String>> messages) {

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("DEEPSEEK_API_KEY 未设置");
            return LlmReply.textOnly(
                    "【配置缺失】没有读到环境变量 DEEPSEEK_API_KEY。设置后需要重启 IDEA 才生效。");
        }

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", model);
            payload.put("messages", messages);
            payload.put("stream", false);
            payload.put("temperature", 0.3);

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
                return LlmReply.textOnly(
                        "【模型调用失败】HTTP " + resp.statusCode() + "，原因见后端控制台日志。");
            }

            JsonNode root = objectMapper.readTree(resp.body());

            String content = root.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                content = "（模型返回了空内容）";
            }

            int promptTokens = root.path("usage").path("prompt_tokens").asInt(0);
            int completionTokens = root.path("usage").path("completion_tokens").asInt(0);
            double cost = calculateCost(promptTokens, completionTokens);

            log.debug("模型调用完成 prompt={} completion={} cost={}元",
                    promptTokens, completionTokens, String.format("%.6f", cost));

            return new LlmReply(content, promptTokens, completionTokens, cost);

        } catch (java.net.http.HttpTimeoutException e) {
            log.error("LLM 调用超时", e);
            return LlmReply.textOnly(
                    "【模型调用超时】超过 " + timeout.toSeconds() + " 秒没有返回，稍后重试。");
        } catch (Exception e) {
            log.error("LLM 调用异常", e);
            return LlmReply.textOnly(
                    "【模型调用异常】" + e.getClass().getSimpleName() + "，详情见后端日志。");
        }
    }

    /**
     * 成本 = 输入 token × 输入单价 + 输出 token × 输出单价。
     * 单价单位是「元/百万 token」，所以要除以 1_000_000。
     */
    private double calculateCost(int promptTokens, int completionTokens) {
        return (promptTokens / 1_000_000.0) * inputPricePerMillion
                + (completionTokens / 1_000_000.0) * outputPricePerMillion;
    }
}
