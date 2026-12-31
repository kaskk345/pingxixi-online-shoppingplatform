package com.mall.entity;

import com.mall.entity.enums.AfterSaleStatus;
import com.mall.entity.enums.AfterSaleType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 售后服务申请：客户针对订单中的「某一件商品」发起，填写标题、描述与问题图片；
 * 商家线上接收后与客户线下协商，并登记处理结果（退货 / 退款）或驳回。
 */
@Entity
@Table(name = "after_sale_request", indexes = {
        @Index(name = "idx_after_sale_order", columnList = "orderId"),
        @Index(name = "idx_after_sale_customer", columnList = "customerId"),
        @Index(name = "idx_after_sale_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AfterSaleRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 售后单号：展示给买卖双方 */
    @Column(nullable = false, unique = true, length = 32)
    private String requestNo;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false, length = 32)
    private String orderNo;

    /** 申请售后的订单明细（某一件商品） */
    @Column(nullable = false)
    private Long orderItemId;

    private Long productId;

    @Column(nullable = false, length = 100)
    private String productName;

    @Column(length = 500)
    private String productImage;

    @Column(nullable = false)
    private Long customerId;

    @Column(length = 50)
    private String buyerName;

    @Column(length = 20)
    private String buyerPhone;

    /** 申请类型：退货 / 退款 */
    @Enumerated(EnumType.STRING)
    @Column(name = "apply_type", nullable = false, length = 20)
    private AfterSaleType type;

    /** 申请售后数量（不超过购买数量） */
    @Column(nullable = false)
    private Integer quantity;

    /** 问题标题 */
    @Column(nullable = false, length = 100)
    private String title;

    /** 问题描述 */
    @Column(columnDefinition = "TEXT")
    private String description;

    /** 问题图片，逗号分隔的 URL（复用 /uploads 静态资源） */
    @Column(columnDefinition = "TEXT")
    private String images;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AfterSaleStatus status;

    /** 最终处理结果：退货 / 退款（驳回或处理中为空） */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private AfterSaleType resultType;

    /** 处理结果说明 */
    @Column(length = 500)
    private String resultRemark;

    /** 商家协商记录：多条按时间追加 */
    @Column(columnDefinition = "TEXT")
    private String sellerReply;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime repliedAt;

    private LocalDateTime finishedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (status == null) {
            status = AfterSaleStatus.PENDING;
        }
        if (quantity == null) {
            quantity = 1;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
