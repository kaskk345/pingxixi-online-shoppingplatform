package com.mall.controller;

import com.mall.common.BizException;
import com.mall.common.Result;
import com.mall.dto.AfterSaleView;
import com.mall.entity.enums.AfterSaleStatus;
import com.mall.entity.enums.AfterSaleType;
import com.mall.service.AfterSaleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 卖家售后服务：查看申请、线上回复协商、登记处理结果（退货 / 退款）或驳回。
 */
@RestController
@RequestMapping("/api/seller/after-sales")
@RequiredArgsConstructor
public class SellerAfterSaleController {

    private final AfterSaleService afterSaleService;

    @GetMapping
    public Result<Page<AfterSaleView>> list(@RequestParam(required = false) AfterSaleStatus status,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(afterSaleService.listAll(status, PageRequest.of(page, size)));
    }

    @GetMapping("/{id}")
    public Result<AfterSaleView> detail(@PathVariable Long id) {
        return Result.ok(afterSaleService.get(id));
    }

    @GetMapping("/orders/{orderId}")
    public Result<List<AfterSaleView>> byOrder(@PathVariable Long orderId) {
        return Result.ok(afterSaleService.listByOrder(orderId));
    }

    /** 与客户线下协商后回复（可多次） */
    @PostMapping("/{id}/reply")
    public Result<AfterSaleView> reply(@PathVariable Long id, @Valid @RequestBody ReplyReq req) {
        return Result.ok(afterSaleService.reply(id, req.content()));
    }

    /** 登记处理结果：退货 / 退款 */
    @PostMapping("/{id}/resolve")
    public Result<AfterSaleView> resolve(@PathVariable Long id, @Valid @RequestBody ResolveReq req) {
        AfterSaleType resultType;
        try {
            resultType = AfterSaleType.valueOf(req.resultType());
        } catch (IllegalArgumentException e) {
            throw new BizException("不支持的处理结果");
        }
        return Result.ok(afterSaleService.resolve(id, resultType, req.remark()));
    }

    /** 驳回售后申请 */
    @PostMapping("/{id}/reject")
    public Result<AfterSaleView> reject(@PathVariable Long id, @RequestBody(required = false) RejectReq req) {
        return Result.ok(afterSaleService.reject(id, req == null ? null : req.remark()));
    }

    public record ReplyReq(@NotBlank(message = "请填写协商内容") String content) {
    }

    public record ResolveReq(@NotBlank(message = "请选择处理结果") String resultType, String remark) {
    }

    public record RejectReq(String remark) {
    }
}
