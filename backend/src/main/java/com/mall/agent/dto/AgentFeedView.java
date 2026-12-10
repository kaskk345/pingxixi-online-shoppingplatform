package com.mall.agent.dto;

import java.util.List;

/**
 * ACP feed 响应：{ page, size, total, products }。
 *
 * <p>page 从 1 开始（协议约定），与 Web 端接口的 0-based 分页不同，转换在
 * {@code AgentFeedService} 内完成。</p>
 */
public record AgentFeedView(int page, int size, long total, List<AgentProductView> products) {
}
