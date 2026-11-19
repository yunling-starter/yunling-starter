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

    public String chat(String question) {
        return chat(null, question);
    }

    public String chat(String systemPrompt, String userPrompt) {

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("DEEPSEEK_API_KEY 未设置");
            return "【配置缺失】没有读到环境变量 DEEPSEEK_API_KEY。设置后需要重启 IDEA 才生效。";
        }

        try {
            List<Map<String, String>> messages = new ArrayList<>();
            if (systemPrompt != null && !systemPrompt.isBlank()) {
                messages.add(Map.of("role", "system", "content", systemPrompt));
            }
            messages.add(Map.of("role", "user", "content", userPrompt));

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