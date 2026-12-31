package com.mall.controller;

import com.mall.common.Result;
import com.mall.dto.AddressView;
import com.mall.service.AddressService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 客户收货地址：多地址维护、默认地址设置（C.2 配送升级）。
 */
@RestController
@RequestMapping("/api/customer/addresses")
@RequiredArgsConstructor
public class CustomerAddressController {

    private final AddressService addressService;

    @GetMapping
    public Result<List<AddressView>> list(@RequestAttribute("customerId") Long customerId) {
        return Result.ok(addressService.list(customerId));
    }

    /** 默认地址：下单结算时默认选中 */
    @GetMapping("/default")
    public Result<AddressView> getDefault(@RequestAttribute("customerId") Long customerId) {
        return Result.ok(addressService.getDefault(customerId));
    }

    @PostMapping
    public Result<AddressView> create(@RequestAttribute("customerId") Long customerId,
                                      @Valid @RequestBody AddressReq req) {
        return Result.ok(addressService.create(customerId, req.receiverName(), req.phone(),
                req.address(), req.tag(), req.defaultFlag()));
    }

    @PutMapping("/{id}")
    public Result<AddressView> update(@RequestAttribute("customerId") Long customerId,
                                      @PathVariable Long id,
                                      @Valid @RequestBody AddressReq req) {
        return Result.ok(addressService.update(customerId, id, req.receiverName(), req.phone(),
                req.address(), req.tag(), req.defaultFlag()));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@RequestAttribute("customerId") Long customerId, @PathVariable Long id) {
        addressService.delete(customerId, id);
        return Result.ok();
    }

    @PostMapping("/{id}/default")
    public Result<AddressView> setDefault(@RequestAttribute("customerId") Long customerId,
                                          @PathVariable Long id) {
        return Result.ok(addressService.setDefault(customerId, id));
    }

    public record AddressReq(
            @NotBlank(message = "收货人不能为空") String receiverName,
            @NotBlank(message = "联系电话不能为空")
            @Pattern(regexp = "^1\\d{10}$", message = "请填写正确的 11 位手机号") String phone,
            @NotBlank(message = "收货地址不能为空") String address,
            String tag,
            Boolean defaultFlag
    ) {
    }
}
