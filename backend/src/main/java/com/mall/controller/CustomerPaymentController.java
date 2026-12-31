package com.mall.controller;

import com.mall.common.BizException;
import com.mall.common.Result;
import com.mall.dto.PaymentView;
import com.mall.entity.enums.PaymentChannel;
import com.mall.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 客户在线支付：选择支付渠道完成订单付款。
 */
@RestController
@RequestMapping("/api/customer/payments")
@RequiredArgsConstructor
public class CustomerPaymentController {

    private final PaymentService paymentService;

    /** 可选支付渠道：银行卡、信用卡、支付宝、微信支付 */
    @GetMapping("/channels")
    public Result<List<Map<String, String>>> channels() {
        return Result.ok(paymentService.channels());
    }

    /** 查询某订单的支付单 */
    @GetMapping("/orders/{orderId}")
    public Result<PaymentView> get(@RequestAttribute("customerId") Long customerId,
                                   @PathVariable Long orderId) {
        return Result.ok(paymentService.getByOrderForCustomer(customerId, orderId));
    }

    /** 发起支付（演示环境直接返回支付成功） */
    @PostMapping("/orders/{orderId}/pay")
    public Result<PaymentView> pay(@RequestAttribute("customerId") Long customerId,
                                   @PathVariable Long orderId,
                                   @Valid @RequestBody PayReq req) {
        PaymentChannel channel;
        try {
            channel = PaymentChannel.valueOf(req.channel());
        } catch (IllegalArgumentException e) {
            throw new BizException("不支持的支付方式");
        }
        return Result.ok(paymentService.pay(customerId, orderId, channel));
    }

    public record PayReq(@NotBlank(message = "请选择支付方式") String channel) {
    }
}
