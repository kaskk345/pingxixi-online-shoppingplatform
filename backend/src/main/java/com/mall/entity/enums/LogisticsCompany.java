package com.mall.entity.enums;

/**
 * 线下配送支持的快递物流服务商（优质承运商）。
 */
public enum LogisticsCompany {
    SF("顺丰速运"),
    JD("京东物流"),
    YTO("圆通速递"),
    ZTO("中通快递"),
    YUNDA("韵达速递"),
    EMS("EMS");

    private final String label;

    LogisticsCompany(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static LogisticsCompany of(String code) {
        if (code == null) {
            return null;
        }
        for (LogisticsCompany c : values()) {
            if (c.name().equalsIgnoreCase(code.trim())) {
                return c;
            }
        }
        return null;
    }
}
