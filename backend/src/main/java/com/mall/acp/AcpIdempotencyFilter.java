package com.mall.acp;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 幂等过滤器：所有 ACP 的 POST 请求必须带 Idempotency-Key（UUID，≤255 字符）。
 *
 * 实现要点：
 * 1. 缓存键 = 「接口路径 + Idempotency-Key」，保证同一 key 跨接口互不干扰（商户级作用域）；
 * 2. 命中缓存时直接回放原响应，并加响应头 Idempotent-Replayed: true；
 * 3. 只缓存 2xx 成功响应，4xx/5xx 不缓存，便于客户端修正请求后重试；
 * 4. 缓存保留 24 小时（覆盖对应结算会话的生命周期）。
 */
@Component
public class AcpIdempotencyFilter extends OncePerRequestFilter {

    /** 只对 ACP 路径生效 */
    private static final String[] ACP_PATHS = {"/carts", "/checkout_sessions", "/api/agent/chat"};

    private static final long TTL_MILLIS = 24L * 60 * 60 * 1000;

    private record Cached(int status, String body, String contentType, long storedAt) {
    }

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        if (!"POST".equalsIgnoreCase(request.getMethod()) || !isAcpPath(request)) {
            chain.doFilter(request, response);
            return;
        }

        String key = request.getHeader("Idempotency-Key");
        if (key == null || key.isBlank()) {
            writeError(response, 400, "INVALID_PARAMS", "缺少 Idempotency-Key 请求头（UUID）", "$.headers.Idempotency-Key");
            return;
        }
        if (key.length() > 255) {
            writeError(response, 400, "INVALID_PARAMS", "Idempotency-Key 长度不能超过 255 字符", "$.headers.Idempotency-Key");
            return;
        }

        String cacheKey = request.getRequestURI() + "|" + key;
        Cached cached = cache.get(cacheKey);
        if (cached != null && System.currentTimeMillis() - cached.storedAt() < TTL_MILLIS) {
            replay(response, cached);
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        chain.doFilter(request, wrapper);

        byte[] body = wrapper.getContentAsByteArray();
        int status = wrapper.getStatus();
        if (status >= 200 && status < 300) {
            cache.put(cacheKey, new Cached(status, new String(body, StandardCharsets.UTF_8),
                    response.getContentType(), System.currentTimeMillis()));
        }
        wrapper.copyBodyToResponse();
    }

    private boolean isAcpPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        for (String p : ACP_PATHS) {
            if (uri.equals(p) || uri.startsWith(p + "/")) {
                return true;
            }
        }
        return false;
    }

    private void replay(HttpServletResponse response, Cached cached) throws IOException {
        response.setStatus(cached.status());
        response.setContentType(cached.contentType() == null
                ? MediaType.APPLICATION_JSON_VALUE : cached.contentType());
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Idempotent-Replayed", "true");
        response.getWriter().write(cached.body());
    }

    private void writeError(HttpServletResponse response, int status, String code, String message, String param)
            throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(mapper.writeValueAsString(
                new AcpError("invalid_request", code, message, param)));
    }
}
