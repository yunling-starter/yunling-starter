package com.kmu.yunling.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 每日调用限流。
 *
 * 【为什么必须有】
 * 一旦你把链接发给别人（室友、同学、评委），接口就是公开的。
 * 没有任何限制的话：
 *   - 一个人写个循环刷 1000 次，你的账户余额就没了
 *   - 搜索引擎收录之后，机器人会来爬
 *   - 比赛演示当天如果被刷挂，你连演示都做不了
 *
 * 【为什么按天 + 按 IP 计数】
 *   按天：成本可控（每天最多 N 次 × 单价）
 *   按 IP：防止单个用户刷爆，同时不影响其他人正常用
 *
 * 【为什么用内存 Map，不用 Redis】
 *   单机部署够用。多实例部署时内存计数不共享，
 *   那时候才需要 Redis。现在上 Redis 是过度设计。
 *
 * 【已知局限】
 *   - 重启后计数清零（可接受：重启不频繁）
 *   - 代理/校园网出口 IP 相同的人会共享额度（可接受）
 *   - 内存会随 IP 数量增长（每天清理一次旧记录）
 */
@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);

    /** 每个 IP 每天最多几次模型调用。 */
    private final int dailyLimit;

    /** key = 日期 + IP，value = 当天已用次数。 */
    private final Map<String, AtomicInteger> counter = new ConcurrentHashMap<>();

    /** 记录当前是哪一天，跨天时清空计数。 */
    private volatile LocalDate currentDay = LocalDate.now();

    public RateLimitService(@Value("${app.rate-limit.daily-per-ip:100}") int dailyLimit) {
        this.dailyLimit = dailyLimit;
    }

    /**
     * 尝试消耗一次额度。
     *
     * @return true 表示放行，false 表示今天超额了
     */
    public boolean tryAcquire(String clientIp) {

        String ip = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp;

        LocalDate today = LocalDate.now();
        if (!today.equals(currentDay)) {
            // 跨天了，清空所有计数（顺手释放内存）
            counter.clear();
            currentDay = today;
            log.info("限流计数器已重置，新的一天：{}", today);
        }

        String key = today + "|" + ip;
        AtomicInteger used = counter.computeIfAbsent(key, k -> new AtomicInteger(0));

        int now = used.incrementAndGet();
        if (now > dailyLimit) {
            log.warn("IP {} 今日调用已达上限 {} 次", ip, dailyLimit);
            return false;
        }
        return true;
    }

    /** 查询某个 IP 今天已用多少次（用于调试和排查）。 */
    public int usedToday(String clientIp) {
        AtomicInteger used = counter.get(LocalDate.now() + "|" + clientIp);
        return used == null ? 0 : used.get();
    }

    public int getDailyLimit() {
        return dailyLimit;
    }
}
