package com.mall.acp;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * ACP 购物车接口（阶段 2），共 4 个端点：
 *   POST /carts                  创建购物车
 *   GET  /carts/{id}             检索购物车
 *   PUT  /carts/{id}             更新（全量替换 line_items）
 *   POST /carts/{id}/cancel      取消购物车
 * 另提供 POST /carts/import 供 Web 端购物车导入，演示「人在 Web 逛、agent 结算」的混合流程。
 */
@RestController
@RequestMapping("/carts")
@RequiredArgsConstructor
public class AcpCartController {

    private final AcpCartService cartService;

    @PostMapping
    public ResponseEntity<AcpDtos.CartView> create(@RequestBody(required = false) CartReq req) {
        AcpDtos.CartView view = cartService.create(
                req == null ? null : req.line_items(),
                req == null ? null : req.buyer());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping("/{id}")
    public AcpDtos.CartView get(@PathVariable String id) {
        return cartService.get(id);
    }

    @PutMapping("/{id}")
    public AcpDtos.CartView update(@PathVariable String id, @RequestBody(required = false) CartReq req) {
        return cartService.replace(
                id,
                req == null ? null : req.line_items(),
                req == null ? null : req.buyer());
    }

    @PostMapping("/{id}/cancel")
    public AcpDtos.CartView cancel(@PathVariable String id) {
        return cartService.cancel(id);
    }

    /** Web 端购物车导入：把商城已有购物车内容映射为 Cart 资源交给智能体 */
    @PostMapping("/import")
    public ResponseEntity<AcpDtos.CartView> importFromWeb(@RequestBody(required = false) CartReq req) {
        AcpDtos.CartView view = cartService.importFromWeb(
                req == null ? null : req.line_items(),
                req == null ? null : req.buyer());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    public record CartReq(List<AcpDtos.LineItemRef> line_items, AcpDtos.Buyer buyer) {
    }
}
