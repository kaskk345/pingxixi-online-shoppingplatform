package com.mall.acp;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * ACP 发现文档与商品 feed 接口（阶段 1）。
 *
 * 发现文档 GET /.well-known/acp.json 是阶段 1 必做验收项，平台据此了解能力与入口。
 */
@RestController
@RequiredArgsConstructor
public class AcpDiscoveryController {

    private final AcpProperties properties;
    private final AcpFeedService feedService;

    /** 发现文档：无需鉴权，平台按此发现入口 */
    @GetMapping("/.well-known/acp.json")
    public AcpDtos.DiscoveryDocument discovery() {
        String base = properties.getPublicBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return new AcpDtos.DiscoveryDocument(
                properties.getMerchantName(),
                new AcpDtos.ProtocolInfo("acp", List.of(properties.getProtocolVersion())),
                List.of("rest"),
                new AcpDtos.Capabilities(List.of("product_feed", "carts", "checkout", "agent_chat")),
                new AcpDtos.Endpoints(
                        base + "/api/agent/feed",
                        base + "/carts",
                        base + "/checkout_sessions",
                        base + "/api/agent/chat"
                )
        );
    }

    /** 根路径提示：便于直接打开公网地址时看到服务状态与正确入口 */
    @GetMapping("/")
    public Map<String, Object> home() {
        String base = properties.getPublicBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return Map.of(
                "service", properties.getMerchantName(),
                "status", "ok",
                "discovery", base + "/.well-known/acp.json",
                "feed", base + "/api/agent/feed",
                "cart", base + "/carts",
                "checkout", base + "/checkout_sessions",
                "agent", base + "/api/agent/chat"
        );
    }

    /** 商品 feed：分页查询，鉴权与版本由 AcpProtocolInterceptor 校验 */
    @GetMapping("/api/agent/feed")
    public AcpDtos.FeedResponse feed(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "50") int size) {
        return feedService.feed(page, size);
    }
}
