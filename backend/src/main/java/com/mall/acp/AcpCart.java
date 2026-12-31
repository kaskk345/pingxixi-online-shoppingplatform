package com.mall.acp;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * ACP 购物车（Cart 资源）：
 * 结算前的购物篮，用于逛、加购、估算价格；不扣库存、不触发支付、无状态机。
 * 购物车 24 小时过期，过期后检索返回 CART_NOT_FOUND。
 */
@Entity
@Table(name = "acp_cart", indexes = {
        @Index(name = "idx_acp_cart_expire", columnList = "expiresAt")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AcpCart {

    @Id
    @Column(length = 40)
    private String id;

    /** 明细 JSON：[{id, quantity}]（商品 id 使用 Product.id 字符串） */
    @Column(columnDefinition = "TEXT")
    private String lineItemsJson;

    /** 买家标识 JSON：{id,name,email,phone}，四个字段均可选 */
    @Column(columnDefinition = "TEXT")
    private String buyerJson;

    @Column(length = 10)
    @Builder.Default
    private String currency = "CNY";

    /** 已取消：之后访问该 id 返回 404 */
    @Column(nullable = false)
    @Builder.Default
    private Boolean canceled = false;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (currency == null) {
            currency = "CNY";
        }
        if (canceled == null) {
            canceled = false;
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
