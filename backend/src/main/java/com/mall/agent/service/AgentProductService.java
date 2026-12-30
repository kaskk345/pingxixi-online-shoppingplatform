package com.mall.agent.service;

import com.mall.agent.AgentProperties;
import com.mall.agent.dto.AgentProductView;
import com.mall.agent.web.AgentNotFoundException;
import com.mall.entity.Product;
import com.mall.repository.ProductRepository;
import org.springframework.stereotype.Service;

/**
 * 商品详情：按 id 读取单个可购买商品。
 *
 * <p>口径与 feed 保持一致——状态必须是「在售 / 已恢复在售」且库存大于 0。
 * 不满足时一并返回 404，让智能体直接放弃这个 sku，而不是拿到一条无法下单的数据。</p>
 */
@Service
public class AgentProductService {

    private final ProductRepository productRepository;
    private final AgentProperties agentProperties;

    public AgentProductService(ProductRepository productRepository, AgentProperties agentProperties) {
        this.productRepository = productRepository;
        this.agentProperties = agentProperties;
    }

    public AgentProductView detail(long id) {
        Product product = productRepository.findById(id)
                // 状态为空视为不可售：宁可 404，也不要下发一条无法下单的商品
                .filter(item -> item.getStatus() != null && item.getStatus().buyable())
                .filter(item -> item.getStock() != null && item.getStock() > 0)
                .orElseThrow(() -> new AgentNotFoundException(
                        "PRODUCT_NOT_FOUND", "商品不存在或当前不可购买", "id"));
        return AgentProductView.of(product, agentProperties.getPublicBaseUrl());
    }
}
