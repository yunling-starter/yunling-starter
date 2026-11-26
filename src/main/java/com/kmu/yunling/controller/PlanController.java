package com.kmu.yunling.controller;

import com.kmu.yunling.service.PlanRequest;
import com.kmu.yunling.service.PlanResult;
import com.kmu.yunling.service.PlanService;
import com.kmu.yunling.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 行程规划接口。
 *
 * 一次行程规划消耗的 token 比一次问答多得多（要生成整份日程），
 * 所以这里的限流额度和问答共用同一个池子 —— 防止有人反复点「重新生成」刷爆账单。
 */
@RestController
@RequestMapping("/api")
public class PlanController {

    private final PlanService planService;
    private final RateLimitService rateLimitService;

    public PlanController(PlanService planService, RateLimitService rateLimitService) {
        this.planService = planService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/plan")
    public Map<String, Object> plan(@RequestBody Map<String, Object> body,
                                    HttpServletRequest request) {

        String ip = clientIp(request);
        if (!rateLimitService.tryAcquire(ip)) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", 429);
            err.put("message", "今天的体验额度已用完（每个 IP 每天 "
                    + rateLimitService.getDailyLimit() + " 次），明天再来试试吧。");
            return err;
        }

        int days = intOf(body.get("days"), 3);
        if (days < 1 || days > 10) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", 400);
            err.put("message", "天数需要在 1 到 10 之间");
            return err;
        }

        Integer budget = null;
        Object rawBudget = body.get("budget");
        if (rawBudget != null && !String.valueOf(rawBudget).isBlank()) {
            int b = intOf(rawBudget, -1);
            if (b > 0) {
                budget = b;
            }
        }

        PlanRequest req = new PlanRequest(
                days,
                strOf(body.get("startCity")),
                budget,
                strOf(body.get("companions")),
                strOf(body.get("interests")),
                strOf(body.get("mustVisit"))
        );

        PlanResult result = planService.plan(req);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("content", result.content());
        resp.put("citations", result.citations());
        resp.put("grounded", result.grounded());
        resp.put("notice", result.grounded()
                ? PlanService.NOTICE_GROUNDED
                : PlanService.NOTICE_FALLBACK);
        resp.put("latencyMs", result.latencyMs());
        resp.put("costYuan", round6(result.costYuan()));
        return resp;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private double round6(double value) {
        return Math.round(value * 1_000_000.0) / 1_000_000.0;
    }

    private int intOf(Object value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String strOf(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
