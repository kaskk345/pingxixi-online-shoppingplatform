package com.mall.agent.controller;

import com.mall.agent.dto.AgentFeedView;
import com.mall.agent.service.AgentFeedService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商品 FEED（阶段 1）：{@code GET /api/agent/feed?page=1&size=50}。
 *
 * <p>返回裸 JSON（{@code page/size/total/products}），**不使用** Web 端的
 * {@code Result} 包装，否则平台按 ACP 协议解析会失败。</p>
 */
@RestController
@RequestMapping("/api/agent")
public class AgentFeedController {

    private final AgentFeedService feedService;

    public AgentFeedController(AgentFeedService feedService) {
        this.feedService = feedService;
    }

    @GetMapping("/feed")
    public AgentFeedView feed(@RequestParam(defaultValue = "1") int page,
                              @RequestParam(defaultValue = "50") int size) {
        return feedService.feed(page, size);
    }
}
