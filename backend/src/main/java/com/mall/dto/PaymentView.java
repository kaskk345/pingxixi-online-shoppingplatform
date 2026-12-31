package com.mall.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付单视图：客户与卖家共用。
 */
public record PaymentView(
        Long id,
        String paymentNo,
        Long orderId,
        String orderNo,
        BigDecimal amount,
        String channel,
        String channelLabel,
        String status,
        String statusLabel,
        String tradeNo,
        String refundRemark,
        LocalDateTime createdAt,
        LocalDateTime paidAt,
        LocalDateTime refundedAt
) {
}
