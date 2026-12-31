package com.mall.acp;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * ACP 结算会话（Checkout Session）：
 * 结算的权威状态载体，状态机为 in_progress → completed / canceled。
 * complete 时校验并直扣 product.stock，生成订单（业务状态为「待支付」）。
 */
@Entity
@Table(name = "acp_checkout_session", indexes = {
        @Index(name = "idx_acp_cs_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AcpCheckoutSession {

    @Id
    @Column(length = 40)
    private String id;

    /** in_progress / completed / canceled */
    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "in_progress";

    @Column(length = 10)
    @Builder.Default
    private String currency = "CNY";

    /** 明细 JSON：[{id, quantity}] */
    @Column(columnDefinition = "TEXT")
    private String lineItemsJson;

    /** 买家 JSON：{id,name,email,phone} */
    @Column(columnDefinition = "TEXT")
    private String buyerJson;

    /** 收货地址 JSON：{recipient,phone,address} */
    @Column(columnDefinition = "TEXT")
    private String shippingAddressJson;

    /** 完成后生成的订单号（学生商城内部订单） */
    @Column(length = 40)
    private String orderNo;

    /** 完成后生成的订单主键，便于回查 */
    private Long orderId;

    /** 成交时归属的客户账号（手机号隐形注册或已存在账号） */
    private Long customerId;

    @Column(columnDefinition = "TEXT")
    private String messagesJson;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime completedAt;

    private LocalDateTime canceledAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (status == null) {
            status = "in_progress";
        }
        if (currency == null) {
            currency = "CNY";
        }
        if (expiresAt == null) {
            expiresAt = now.plusHours(24);
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
