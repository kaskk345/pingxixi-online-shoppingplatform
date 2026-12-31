package com.mall.entity.enums;

/**
 * 在线支付渠道：
 * 1. 银行卡 / 信用卡（银联在线支付）；
 * 2. 第三方支付：支付宝、微信支付。
 */
public enum PaymentChannel {
    BANK_CARD("银行卡"),
    CREDIT_CARD("信用卡"),
    ALIPAY("支付宝"),
    WECHAT("微信支付");

    private final String label;

    PaymentChannel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
