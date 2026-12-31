package com.mall.acp;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * ACP 结算会话接口（阶段 3），共 5 个端点：
 *   POST /checkout_sessions                    创建结算会话
 *   POST /checkout_sessions/{id}               更新（改数量 / 增删商品）
 *   GET  /checkout_sessions/{id}               检索权威状态
 *   POST /checkout_sessions/{id}/complete      完成下单（生成订单、校验并扣减库存）
 *   POST /checkout_sessions/{id}/cancel        取消
 */
@RestController
@RequestMapping("/checkout_sessions")
@RequiredArgsConstructor
public class AcpCheckoutController {

    private final AcpCheckoutService checkoutService;

    @PostMapping
    public ResponseEntity<AcpDtos.CheckoutSessionView> create(@RequestBody(required = false) SessionReq req) {
        AcpDtos.CheckoutSessionView view = checkoutService.create(
                req == null ? null : req.buyer(),
                req == null ? null : req.line_items(),
                req == null ? null : req.currency());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @PostMapping("/{id}")
    public AcpDtos.CheckoutSessionView update(@PathVariable String id,
                                              @RequestBody(required = false) SessionReq req) {
        return checkoutService.update(
                id,
                req == null ? null : req.line_items(),
                req == null ? null : req.buyer());
    }

    @GetMapping("/{id}")
    public AcpDtos.CheckoutSessionView get(@PathVariable String id) {
        return checkoutService.get(id);
    }

    /** 完成下单：课程环境不碰真钱，payment_data 省略，语义即生成订单 */
    @PostMapping("/{id}/complete")
    public AcpDtos.CheckoutSessionView complete(@PathVariable String id,
                                                @RequestBody(required = false) CompleteReq req) {
        return checkoutService.complete(
                id,
                req == null ? null : req.buyer(),
                req == null ? null : req.shipping_address());
    }

    @PostMapping("/{id}/cancel")
    public AcpDtos.CheckoutSessionView cancel(@PathVariable String id) {
        return checkoutService.cancel(id);
    }

    public record SessionReq(List<AcpDtos.LineItemRef> line_items, AcpDtos.Buyer buyer, String currency) {
    }

    public record CompleteReq(AcpDtos.Buyer buyer, AcpDtos.ShippingAddress shipping_address) {
    }
}
