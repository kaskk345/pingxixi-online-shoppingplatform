package com.mall.entity.enums;

/**
 * 售后处理状态：
 *   待处理 --(商家回复)--> 协商中 --(商家给出处理结果)--> 已解决
 *                              \--(商家驳回)--> 已驳回
 *   客户可在「待处理 / 协商中」撤销申请。
 */
public enum AfterSaleStatus {
    PENDING("待处理"),
    NEGOTIATING("协商中"),
    RESOLVED("已解决"),
    REJECTED("已驳回"),
    CANCELED("已撤销");

    private final String label;

    AfterSaleStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean closable() {
        return this == PENDING || this == NEGOTIATING;
    }
}
