package com.mall.controller;

import com.mall.common.BizException;
import com.mall.common.Result;
import com.mall.dto.AfterSaleView;
import com.mall.entity.enums.AfterSaleType;
import com.mall.service.AfterSaleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 客户售后服务：按订单中的某件商品提交售后申请、查看进度、撤销申请。
 */
@RestController
@RequestMapping("/api/customer/after-sales")
@RequiredArgsConstructor
public class CustomerAfterSaleController {

    private final AfterSaleService afterSaleService;

    @GetMapping
    public Result<List<AfterSaleView>> list(@RequestAttribute("customerId") Long customerId) {
        return Result.ok(afterSaleService.listByCustomer(customerId));
    }

    @GetMapping("/{id}")
    public Result<AfterSaleView> detail(@RequestAttribute("customerId") Long customerId,
                                        @PathVariable Long id) {
        return Result.ok(afterSaleService.getForCustomer(customerId, id));
    }

    /** 提交售后申请单：标题、描述与问题图片 */
    @PostMapping
    public Result<AfterSaleView> create(@RequestAttribute("customerId") Long customerId,
                                        @Valid @RequestBody CreateReq req) {
        AfterSaleType type;
        try {
            type = AfterSaleType.valueOf(req.type());
        } catch (IllegalArgumentException e) {
            throw new BizException("不支持的售后类型");
        }
        return Result.ok(afterSaleService.create(customerId, req.orderId(), req.orderItemId(), type,
                req.quantity(), req.title(), req.description(), req.images()));
    }

    /** 撤销售后申请 */
    @PostMapping("/{id}/cancel")
    public Result<AfterSaleView> cancel(@RequestAttribute("customerId") Long customerId,
                                        @PathVariable Long id) {
        return Result.ok(afterSaleService.cancelByCustomer(customerId, id));
    }

    public record CreateReq(
            @NotNull(message = "订单不能为空") Long orderId,
            @NotNull(message = "请选择售后商品") Long orderItemId,
            @NotBlank(message = "请选择售后类型") String type,
            Integer quantity,
            @NotBlank(message = "请填写问题标题")
            @Size(max = 100, message = "标题不能超过 100 字") String title,
            @NotBlank(message = "请描述商品问题")
            @Size(max = 1000, message = "问题描述不能超过 1000 字") String description,
            String images
    ) {
    }
}
