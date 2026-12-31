package com.mall.dto;

/**
 * 收货地址视图。
 */
public record AddressView(
        Long id,
        String receiverName,
        String phone,
        String address,
        String tag,
        boolean defaultFlag
) {
}
