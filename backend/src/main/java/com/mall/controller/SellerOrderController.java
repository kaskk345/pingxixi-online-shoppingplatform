package com.mall.controller;

import com.mall.common.BizException;
import com.mall.common.Result;
import com.mall.dto.LogisticsView;
import com.mall.dto.OrderView;
import com.mall.entity.enums.LogisticsCompany;
import com.mall.entity.enums.OrderStatus;
import com.mall.service.LogisticsService;
import com.mall.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 卖家订单管理：确认 -> 备货完成 -> 发货（登记快递）-> 交易完成；交易完成前可取消。
 */
@RestController
@RequestMapping("/api/seller/orders")
@RequiredArgsConstructor
public class SellerOrderController {

    private final OrderService orderService;
    private final LogisticsService logisticsService;

    @GetMapping
    public Result<Page<OrderView>> list(@RequestParam(required = false) OrderStatus status,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return Result.ok(orderService.listAll(status, pageable));
    }

    /** 可选快递物流服务商（顺丰、京东等） */
    @GetMapping("/meta/logistics-companies")
    public Result<List<Map<String, String>>> logisticsCompanies() {
        return Result.ok(Arrays.stream(LogisticsCompany.values())
                .map(c -> Map.of("value", c.name(), "label", c.getLabel()))
                .toList());
    }

    @GetMapping("/{id}")
    public Result<OrderView> detail(@PathVariable Long id) {
        return Result.ok(orderService.get(id));
    }

    /** 物流轨迹（卖家查看） */
    @GetMapping("/{id}/logistics")
    public Result<LogisticsView> logistics(@PathVariable Long id) {
        return Result.ok(logisticsService.viewForSeller(id));
    }

    @PostMapping("/{id}/confirm")
    public Result<OrderView> confirm(@PathVariable Long id) {
        return Result.ok(orderService.confirm(id));
    }

    @PostMapping("/{id}/prepare")
    public Result<OrderView> prepare(@PathVariable Long id) {
        return Result.ok(orderService.prepare(id));
    }

    /** 发货：必须选择快递公司并填写运单号 */
    @PostMapping("/{id}/ship")
    public Result<OrderView> ship(@PathVariable Long id, @Valid @RequestBody ShipReq req) {
        LogisticsCompany company = LogisticsCompany.of(req.company());
        if (company == null) {
            throw new BizException("请选择快递物流服务商");
        }
        return Result.ok(orderService.ship(id, company, req.trackingNo()));
    }

    @PostMapping("/{id}/complete")
    public Result<OrderView> complete(@PathVariable Long id) {
        return Result.ok(orderService.complete(id));
    }

    /** 取消订单：交易完成之前 */
    @PostMapping("/{id}/cancel")
    public Result<OrderView> cancel(@PathVariable Long id, @RequestBody(required = false) CancelReq req) {
        return Result.ok(orderService.cancelBySeller(id, req == null ? null : req.reason()));
    }

    public record ShipReq(
            @NotBlank(message = "请选择快递物流服务商") String company,
            @NotBlank(message = "请填写快递运单号") String trackingNo
    ) {
    }

    public record CancelReq(String reason) {
    }
}
