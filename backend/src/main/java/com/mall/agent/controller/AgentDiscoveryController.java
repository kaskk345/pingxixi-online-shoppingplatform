package com.mall.agent.controller;

import com.mall.agent.AgentProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ACP 发现文档：{@code GET /.well-known/acp.json}。
 *
 * <p>平台据此了解我方能力与接口入口。该路径不在 {@code /api/agent/**} 下，
 * 因此不走 Bearer 鉴权（协议中属于公开元信息）。</p>
 *
 * <p>随着阶段推进，{@code capabilities.services} 与 {@code endpoints} 逐步增补：
 * 阶段 1 只有 product_feed，阶段 2 加 carts，阶段 3 加 checkout_sessions，
 * 阶段 4 加 agent_chat。</p>
 */
@RestController
public class AgentDiscoveryController {

    private final AgentProperties properties;

    public AgentDiscoveryController(AgentProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/.well-known/acp.json")
    public Map<String, Object> discovery() {
        String base = baseUrl();

        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("name", properties.getName());
        doc.put("protocol", Map.of(
                "name", "acp",
                "supported_versions", List.of(properties.getVersion())));
        doc.put("transports", List.of("rest"));
        doc.put("capabilities", Map.of("services", List.of("product_feed", "product_detail")));

        Map<String, String> endpoints = new LinkedHashMap<>();
        endpoints.put("product_feed", base + "/api/agent/feed");
        endpoints.put("product_detail", base + "/api/agent/products/{id}");
        doc.put("endpoints", endpoints);

        return doc;
    }

    private String baseUrl() {
        String base = properties.getPublicBaseUrl();
        if (base == null || base.isBlank()) {
            return "";
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
