package com.mall.agent.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mall.agent.AgentProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 智能体接口鉴权：校验 {@code Authorization: Bearer <api-key>}。
 *
 * <p>与 Web 端的 {@code X-Token} 双轨并行，互不影响。
 * 失败时按 ACP 协议返回裸错误对象（不是 Result 包装）。</p>
 */
@Component
public class AgentAuthInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    /** 记录请求开始时刻，供 afterCompletion 计算耗时 */
    private static final String START_ATTR = "agentStartAt";

    private static final Logger log = LoggerFactory.getLogger(AgentAuthInterceptor.class);

    private final AgentProperties properties;
    private final AgentRateLimiter rateLimiter;
    private final ObjectMapper mapper = new ObjectMapper();

    public AgentAuthInterceptor(AgentProperties properties, AgentRateLimiter rateLimiter) {
        this.properties = properties;
        this.rateLimiter = rateLimiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!isValid(request.getHeader("Authorization"))) {
            writeJson(response, HttpStatus.UNAUTHORIZED, AgentApiError.unauthorized());
            return false;
        }

        // 协议版本随响应下发，平台据此判断能力集合
        String version = properties.getVersion();
        if (version != null && !version.isBlank()) {
            response.setHeader("API-Version", version);
        }

        // 鉴权通过后才计数，避免把扫描器/错误密钥也算进正常调用方额度
        long retryAfter = rateLimiter.acquire(properties.getApiKey());
        if (retryAfter > 0) {
            response.setHeader("Retry-After", String.valueOf(retryAfter));
            writeJson(response, HttpStatus.TOO_MANY_REQUESTS, AgentApiError.rateLimited(retryAfter));
            return false;
        }

        request.setAttribute(START_ATTR, System.currentTimeMillis());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        Object start = request.getAttribute(START_ATTR);
        long cost = start instanceof Long since ? System.currentTimeMillis() - since : -1L;
        // 结构化留痕：谁在什么时候取了什么，出问题可直接按行追溯
        log.info("agent-call method={} uri={} status={} cost={}ms ip={}",
                request.getMethod(), request.getRequestURI(), response.getStatus(), cost,
                request.getRemoteAddr());
    }

    private void writeJson(HttpServletResponse response, HttpStatus status, AgentApiError body)
            throws Exception {
        response.setStatus(status.value());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(mapper.writeValueAsString(body));
    }

    private boolean isValid(String header) {
        String expected = properties.getApiKey();
        if (expected == null || expected.isBlank() || header == null) {
            return false;
        }
        if (!header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return false;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return !token.isEmpty() && constantTimeEquals(token, expected);
    }

    /** 定长比较，避免按字符提前返回泄露 key 长度信息 */
    private boolean constantTimeEquals(String a, String b) {
        if (a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }
}
