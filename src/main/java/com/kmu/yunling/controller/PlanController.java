package com.kmu.yunling.controller;

import com.kmu.yunling.service.PlanRequest;
import com.kmu.yunling.service.PlanResult;
import com.kmu.yunling.service.PlanService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 行程规划接口。
 *
 * 请求：
 *   POST /api/plan
 *   {
 *     "days": 4,
 *     "startCity": "丽江",
 *     "budget": 4000,
 *     "companions": "带父母",
 *     "interests": "自然风光,少走路",
 *     "mustVisit": "玉龙雪山,丽江古城"
 *   }
 *
 * 返回：
 *   {
 *     "content": "## Day 1 · ……（Markdown 文本）",
 *     "citations": [...],
 *     "grounded": true,
 *     "notice": "……",
 *     "latencyMs": 12345
 *   }
 */
@RestController
@RequestMapping("/api")
public class PlanController {

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @PostMapping("/plan")
    public Map<String, Object> plan(@RequestBody Map<String, Object> body) {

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
        return resp;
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
