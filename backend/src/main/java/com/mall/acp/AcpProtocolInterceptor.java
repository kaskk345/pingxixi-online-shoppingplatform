package com.mall.acp;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * ACP 协议拦截器：校验 Bearer 鉴权与 API-Version 版本头。
 *
 * 1. 鉴权：Authorization: Bearer <key>，key 与 mall.acp.api-key 一致；失败返回 401 UNAUTHORIZED。
 * 2. 版本：请求头 API-Version 必须为 mall.acp.protocol-version；缺失或不匹配返回 400 INVALID_PARAMS。
 *
 * 关闭方式：mall.acp.require-api-version=false（仅本地调试用）。
 */
@Component
public class AcpProtocolInterceptor implements HandlerInterceptor {

    private final AcpProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();

    public AcpProtocolInterceptor(AcpProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 预检请求放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            return reject(response, AcpException.unauthorized("缺少 Authorization: Bearer 鉴权头"));
        }
        String token = auth.substring("Bearer ".length()).trim();
        if (!properties.getApiKey().equals(token)) {
            return reject(response, AcpException.unauthorized("API Key 不正确"));
        }

        if (properties.isRequireApiVersion()) {
            String version = request.getHeader("API-Version");
            if (version == null || version.isBlank()) {
                return reject(response, AcpException.invalidParams("缺少 API-Version 请求头", "$.headers.API-Version"));
            }
            if (!properties.getProtocolVersion().equals(version.trim())) {
                return reject(response, AcpException.invalidParams(
                        "API-Version 不支持：" + version + "，当前版本为 " + properties.getProtocolVersion(),
                        "$.headers.API-Version"));
            }
        }
        return true;
    }

    private boolean reject(HttpServletResponse response, AcpException e) throws Exception {
        response.setStatus(e.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(mapper.writeValueAsString(
                new AcpError(e.getType(), e.getCode(), e.getMessage(), e.getParam())));
        return false;
    }
}
