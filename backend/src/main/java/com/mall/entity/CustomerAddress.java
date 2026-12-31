package com.mall.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 客户收货地址：同一客户可配置多个地址，其中之一为默认地址（下单时默认选中）。
 */
@Entity
@Table(name = "customer_address", indexes = {
        @Index(name = "idx_address_customer", columnList = "customerId")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerAddress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long customerId;

    @Column(nullable = false, length = 50)
    private String receiverName;

    @Column(nullable = false, length = 20)
    private String phone;

    /** 详细收货地址 */
    @Column(nullable = false, length = 255)
    private String address;

    /** 地址标签：家 / 公司 / 学校等 */
    @Column(length = 20)
    private String tag;

    /** 是否默认地址 */
    @Column(nullable = false)
    private Boolean defaultFlag;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (defaultFlag == null) {
            defaultFlag = false;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
