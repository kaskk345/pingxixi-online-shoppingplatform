package com.mall.controller;

import com.mall.common.Result;
import com.mall.dto.LogisticsView;
import com.mall.dto.OrderView;
import com.mall.entity.enums.LogisticsCompany;
import com.mall.service.LogisticsService;
import com.mall.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 客户订单：查看、取消（开始发货前）、物流轨迹查询。
 */
@RestController
@RequestMapping("/api/customer/orders")
@RequiredArgsConstructor
public class CustomerOrderController {

    private final OrderService orderService;
    private final LogisticsService logisticsService;

    @GetMapping
    public Result<List<OrderView>> list(@RequestAttribute("customerId") Long customerId) {
        return Result.ok(orderService.listByCustomer(customerId));
    }

    /** 可选快递物流服务商（与卖家端一致） */
    @GetMapping("/meta/logistics-companies")
    public Result<List<Map<String, String>>> logisticsCompanies() {
        return Result.ok(Arrays.stream(LogisticsCompany.values())
                .map(c -> Map.of("value", c.name(), "label", c.getLabel()))
                .toList());
    }

    @GetMapping("/{id}")
    public Result<OrderView> detail(@RequestAttribute("customerId") Long customerId, @PathVariable Long id) {
        return Result.ok(orderService.getForCustomer(customerId, id));
    }

    /** 查询发货后的物流状态 */
    @GetMapping("/{id}/logistics")
    public Result<LogisticsView> logistics(@RequestAttribute("customerId") Long customerId,
                                           @PathVariable Long id) {
        return Result.ok(logisticsService.viewForCustomer(customerId, id));
    }

    /** 取消订单：订单处于开始发货之前 */
    @PostMapping("/{id}/cancel")
    public Result<OrderView> cancel(@RequestAttribute("customerId") Long customerId,
                                    @PathVariable Long id,
                                    @RequestBody(required = false) CancelReq req) {
        return Result.ok(orderService.cancelByCustomer(customerId, id, req == null ? null : req.reason()));
    }

    public record CancelReq(String reason) {
    }
}
