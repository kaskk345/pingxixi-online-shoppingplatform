package com.mall.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后申请视图：买卖两端共用。
 */
public record AfterSaleView(
        Long id,
        String requestNo,
        Long orderId,
        String orderNo,
        Long orderItemId,
        Long productId,
        String productName,
        String productImage,
        Long customerId,
        String buyerName,
        String buyerPhone,
        String type,
        String typeLabel,
        Integer quantity,
        String title,
        String description,
        List<String> images,
        String status,
        String statusLabel,
        String resultType,
        String resultTypeLabel,
        String resultRemark,
        String sellerReply,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime repliedAt,
        LocalDateTime finishedAt,
        boolean closable
) {
}
