package com.kmu.yunling.controller;

import com.kmu.yunling.service.ChatResult;
import com.kmu.yunling.service.ChatService;
import com.kmu.yunling.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 对话接口。
 *
 * 这一版新增两件事：
 *   1. 每日限流（按 IP），防止被刷爆账单
 *   2. 返回真实的 costYuan（由 token 用量折算）
 */
@RestController
@RequestMapping("/api")
public class ChatController {

    private final ChatService chatService;
    private final RateLimitService rateLimitService;

    public ChatController(ChatService chatService, RateLimitService rateLimitService) {
        this.chatService = chatService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/chat")
    public Map<String, Object> chat(@RequestBody Map<String, Object> body,
                                    HttpServletRequest request) {

        String ip = clientIp(request);
        if (!rateLimitService.tryAcquire(ip)) {
            return rateLimited();
        }

        String question = body.get("question") == null
                ? "" : String.valueOf(body.get("question")).trim();

        if (question.isEmpty()) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", 400);
            err.put("message", "question 不能为空");
            return err;
        }

        Long conversationId = null;
        Object rawId = body.get("conversationId");
        if (rawId != null) {
            try {
                conversationId = Long.valueOf(String.valueOf(rawId).trim());
            } catch (NumberFormatException e) {
                Map<String, Object> err = new LinkedHashMap<>();
                err.put("code", 400);
                err.put("message", "conversationId 必须是数字");
                return err;
            }
        }

        try {
            ChatResult result = chatService.chat(conversationId, question);

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("conversationId", result.conversationId());
            resp.put("title", result.title());
            resp.put("question", result.question());
            resp.put("answer", result.answer());
            resp.put("citations", result.citations());
            resp.put("grounded", result.grounded());
            resp.put("notice", result.grounded()
                    ? ChatService.NOTICE_GROUNDED
                    : ChatService.NOTICE_FALLBACK);
            resp.put("latencyMs", result.latencyMs());
            resp.put("costYuan", round6(result.costYuan()));
            return resp;

        } catch (IllegalArgumentException e) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", 404);
            err.put("message", e.getMessage());
            return err;
        }
    }

    /**
     * 取客户端 IP。
     *
     * 为什么先看 X-Forwarded-For？
     *   部署到服务器后，请求会先经过 Nginx，getRemoteAddr() 拿到的是 Nginx 的地址（127.0.0.1），
     *   所有用户会被算成同一个 IP，限流就失效了。
     *   规范的反向代理会把真实 IP 放在 X-Forwarded-For 的第一段。
     */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private Map<String, Object> rateLimited() {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("code", 429);
        err.put("message", "今天的体验额度已用完（每个 IP 每天 "
                + rateLimitService.getDailyLimit() + " 次），明天再来试试吧。");
        return err;
    }

    /** 金额保留 6 位小数，避免返回 0.00012300000000000001 这种浮点噪声。 */
    private double round6(double value) {
        return Math.round(value * 1_000_000.0) / 1_000_000.0;
    }
}
