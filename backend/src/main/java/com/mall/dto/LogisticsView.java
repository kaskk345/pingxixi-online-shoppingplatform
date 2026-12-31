package com.mall.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 物流轨迹视图：承运商、运单号与节点时间线。
 */
public record LogisticsView(
        Long orderId,
        String orderNo,
        String company,
        String companyLabel,
        String trackingNo,
        String status,
        String statusLabel,
        List<Trace> traces
) {
    public record Trace(String status, String description, LocalDateTime time) {
    }
}
