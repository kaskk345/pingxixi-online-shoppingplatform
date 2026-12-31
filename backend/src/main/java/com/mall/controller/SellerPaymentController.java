package com.mall.controller;

import com.mall.common.Result;
import com.mall.dto.PaymentView;
import com.mall.entity.enums.PaymentStatus;
import com.mall.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 卖家支付流水：查看全部支付记录与某订单的支付明细。
 */
@RestController
@RequestMapping("/api/seller/payments")
@RequiredArgsConstructor
public class SellerPaymentController {

    private final PaymentService paymentService;

    @GetMapping
    public Result<Page<PaymentView>> list(@RequestParam(required = false) PaymentStatus status,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return Result.ok(paymentService.listAll(status, PageRequest.of(page, size)));
    }

    @GetMapping("/orders/{orderId}")
    public Result<List<PaymentView>> byOrder(@PathVariable Long orderId) {
        return Result.ok(paymentService.listByOrderForSeller(orderId));
    }
}
