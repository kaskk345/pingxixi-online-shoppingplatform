package com.mall.entity.enums;

/**
 * 售后申请类型：退货或退款。
 */
public enum AfterSaleType {
    RETURN("退货"),
    REFUND("退款");

    private final String label;

    AfterSaleType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
