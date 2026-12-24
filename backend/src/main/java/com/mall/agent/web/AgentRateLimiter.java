package com.mall.agent.web;

import com.mall.agent.AgentProperties;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 智能体接口限流：按调用方（api-key）做固定窗口计数。
 *
 * <p>智能体重试远比人点按钮频繁，没有限流时长任务一跑就把库打满。
 * 当前是单实例内存实现，够用且无额外依赖；多实例部署时需换成集中式计数。</p>
 *
 * <p>{@code mall.agent.rate-limit-per-minute <= 0} 表示不限流（仅用于本地压测）。</p>
 */
@Component
public class AgentRateLimiter {

    private static final long WINDOW_MILLIS = 60_000L;

    /** 超过这个条目数就清理过期窗口，避免 IP/密钥维度无限增长 */
    private static final int CLEAN_THRESHOLD = 512;

    private final AgentProperties properties;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public AgentRateLimiter(AgentProperties properties) {
        this.properties = properties;
    }

    /**
     * @param key 调用方标识（当前为 api-key 本身）
     * @return 0 表示放行；大于 0 表示需要等待的秒数
     */
    public long acquire(String key) {
        int limit = properties.getRateLimitPerMinute();
        if (limit <= 0) {
            return 0L;
        }

        long now = System.currentTimeMillis();
        cleanExpired(now);
        Window window = windows.computeIfAbsent(key, k -> new Window(now));
        synchronized (window) {
            if (now - window.start >= WINDOW_MILLIS) {
                window.start = now;
                window.count = 0;
            }
            window.count++;
            if (window.count <= limit) {
                return 0L;
            }
            long remainMillis = WINDOW_MILLIS - (now - window.start);
            return Math.max(1L, (remainMillis + 999L) / 1000L);
        }
    }

    /** 顺带清理整整一个窗口都没再被访问的调用方 */
    private void cleanExpired(long now) {
        if (windows.size() <= CLEAN_THRESHOLD) {
            return;
        }
        windows.entrySet().removeIf(entry -> now - entry.getValue().start >= WINDOW_MILLIS * 2);
    }

    private static final class Window {
        private long start;
        private int count;

        private Window(long start) {
            this.start = start;
        }
    }
}
