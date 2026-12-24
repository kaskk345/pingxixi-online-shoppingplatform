package com.mall.agent.service;

import com.mall.agent.AgentProperties;
import com.mall.agent.dto.AgentFeedView;
import com.mall.agent.dto.AgentProductView;
import com.mall.entity.Product;
import com.mall.entity.enums.ProductStatus;
import com.mall.repository.ProductRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 商品 feed 组装：分页边界处理 + 可购买过滤 + 模型转换。
 *
 * <p>只做只读查询，不修改任何商品数据。</p>
 */
@Service
public class AgentFeedService {

    /** 可被智能体发现的商品状态：在售 / 已恢复在售（与 Web 端可购买口径一致） */
    private static final List<ProductStatus> BUYABLE =
            List.of(ProductStatus.ON_SALE, ProductStatus.RESTORED);

    /** 协议约定 size 上限 100 */
    private static final int MAX_SIZE = 100;

    private final ProductRepository productRepository;

    /** 对外基地址，用于把库内相对图片路径补全为协议要求的绝对地址 */
    private final AgentProperties agentProperties;

    public AgentFeedService(ProductRepository productRepository, AgentProperties agentProperties) {
        this.productRepository = productRepository;
        this.agentProperties = agentProperties;
    }

    /**
     * @param page 页码，从 1 开始（非法值回落为 1）
     * @param size 每页条数，上限 100（非法值回落为 50）
     */
    public AgentFeedView feed(int page, int size) {
        int safePage = page < 1 ? 1 : page;
        int safeSize = size < 1 ? 50 : Math.min(size, MAX_SIZE);

        Pageable pageable = PageRequest.of(safePage - 1, safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Product> result = productRepository.findByStatusInAndStockGreaterThan(BUYABLE, 0, pageable);

        List<AgentProductView> products = result.getContent().stream()
                .map(product -> AgentProductView.of(product, agentProperties.getPublicBaseUrl()))
                .toList();

        return new AgentFeedView(safePage, safeSize, result.getTotalElements(), products);
    }
}
