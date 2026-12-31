package com.mall.entity.enums;

/**
 * 订单状态机（七状态 + 取消终态）：
 *   待支付 --(完成在线支付)--> 已支付 --(商家确认)--> 商家确认 --(备货完成)--> 备货完成
 *   --(发货并填写物流)--> 已发货 --(交易完成)--> 已完成
 *
 * 取消规则：
 * 1. 「开始发货」之前客户可自行取消（待支付 / 已支付 / 商家确认 / 备货完成）；
 * 2. 「交易完成」之前商家可取消（除已完成与已取消外的所有状态）；
 * 3. 已支付的订单取消时自动发起退款。
 */
public enum OrderStatus {
    PENDING_PAYMENT("待支付"),
    PAID("已支付"),
    CONFIRMED("商家确认"),
    PREPARED("备货完成"),
    SHIPPED("已发货"),
    COMPLETED("已完成"),
    CANCELED("已取消");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 客户可取消：开始发货状态之前 */
    public boolean cancellableByCustomer() {
        return this == PENDING_PAYMENT || this == PAID || this == CONFIRMED || this == PREPARED;
    }

    /** 商家可取消：交易完成状态之前 */
    public boolean cancellableBySeller() {
        return this != COMPLETED && this != CANCELED;
    }

    /** 是否仍在履约流程中 */
    public boolean active() {
        return this != COMPLETED && this != CANCELED;
    }

    /** 是否可发起在线支付（仅待支付） */
    public boolean payable() {
        return this == PENDING_PAYMENT;
    }

    /** 是否已完成支付（已支付及其后的履约状态） */
    public boolean paid() {
        return this != PENDING_PAYMENT && this != CANCELED;
    }

    /** 是否可申请售后：已支付且未取消 */
    public boolean afterSaleAllowed() {
        return paid();
    }
}
