package com.mall.agent.controller;

import com.mall.agent.dto.AgentProductView;
import com.mall.agent.service.AgentProductService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商品详情（阶段 1）：{@code GET /api/agent/products/{id}}。
 *
 * <p>返回裸 JSON（单个商品视图），与 feed 中的单条结构完全一致，
 * 平台可以用同一套模型解析。</p>
 */
@RestController
@RequestMapping("/api/agent")
public class AgentProductController {

    private final AgentProductService productService;

    public AgentProductController(AgentProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/products/{id}")
    public AgentProductView detail(@PathVariable long id) {
        return productService.detail(id);
    }
}
