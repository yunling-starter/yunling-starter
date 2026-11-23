package com.kmu.yunling.service;

/**
 * 行程规划的请求参数。
 *
 * 全部字段都用包装类型或字符串，避免前端没传时拿到 0 / null 出错。
 * 真正的默认值在 Controller 里填，这里只做承载。
 */
public record PlanRequest(
        int days,
        String startCity,
        Integer budget,
        String companions,
        String interests,
        String mustVisit
) {
}
