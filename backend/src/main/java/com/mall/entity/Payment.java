package com.mall.entity;

import com.mall.entity.enums.PaymentChannel;
import com.mall.entity.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 在线支付单：一个订单对应一张支付单（订单取消/退款后状态变更，但流水保留可追溯）。
 */
@Entity
@Table(name = "payment", indexes = {
        @Index(name = "idx_payment_order", columnList = "orderId"),
        @Index(name = "idx_payment_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 支付单号：展示给客户与卖家的交易凭证 */
    @Column(nullable = false, unique = true, length = 32)
    private String paymentNo;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false, length = 32)
    private String orderNo;

    @Column(nullable = false)
    private Long customerId;

    /** 支付金额（下单时订单总金额快照） */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PaymentChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    /** 第三方交易流水号（模拟网关返回） */
    @Column(length = 64)
    private String tradeNo;

    /** 退款说明（取消退款 / 售后退款） */
    @Column(length = 255)
    private String refundRemark;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime paidAt;

    private LocalDateTime refundedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        if (status == null) {
            status = PaymentStatus.PENDING;
        }
        if (amount == null) {
            amount = BigDecimal.ZERO;
        }
    }
}
