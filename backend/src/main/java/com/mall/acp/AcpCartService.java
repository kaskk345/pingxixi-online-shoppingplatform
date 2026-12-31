package com.mall.acp;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mall.entity.Product;
import com.mall.entity.enums.ProductStatus;
import com.mall.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * ACP 购物车服务（阶段 2）：
 * 1. Cart 是结算前的购物篮：可逛、加购、估算价格；不扣库存、不触发支付、无状态机；
 * 2. 全量替换语义：PUT 用请求中的 line_items 完全替换，quantity<=0 视为移除；
 * 3. 24 小时过期，过期 / 已取消的购物车返回 CART_NOT_FOUND；
 * 4. 与 Web 购物车映射：Web 端购物车条目可通过「导入」端点转换为 Cart 资源，供智能体接手结算。
 */
@Service
@RequiredArgsConstructor
public class AcpCartService {

    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private final AcpCartRepository cartRepository;
    private final ProductRepository productRepository;
    private final AcpProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();

    /** 创建购物车 */
    @Transactional
    public AcpDtos.CartView create(List<AcpDtos.LineItemRef> lineItems, AcpDtos.Buyer buyer) {
        AcpCart cart = AcpCart.builder()
                .id("cart_" + shortId())
                .lineItemsJson(writeJson(normalize(lineItems)))
                .buyerJson(writeJson(buyer))
                .currency("CNY")
                .canceled(false)
                .expiresAt(LocalDateTime.now().plusHours(24))
                .build();
        return toView(cartRepository.save(cart));
    }

    /** 检索购物车 */
    public AcpDtos.CartView get(String id) {
        return toView(mustGet(id));
    }

    /** 更新（全量替换 line_items）；buyer 传入则一并更新 */
    @Transactional
    public AcpDtos.CartView replace(String id, List<AcpDtos.LineItemRef> lineItems, AcpDtos.Buyer buyer) {
        AcpCart cart = mustGet(id);
        cart.setLineItemsJson(writeJson(normalize(lineItems)));
        if (buyer != null) {
            cart.setBuyerJson(writeJson(buyer));
        }
        return toView(cartRepository.save(cart));
    }

    /** 取消购物车：返回取消前的最终状态，之后访问返回 404 */
    @Transactional
    public AcpDtos.CartView cancel(String id) {
        AcpCart cart = mustGet(id);
        AcpDtos.CartView view = toView(cart);
        cart.setCanceled(true);
        cartRepository.save(cart);
        return view;
    }

    /** 从 Web 端购物车导入（混合流程：人在 Web 逛、agent 结算） */
    @Transactional
    public AcpDtos.CartView importFromWeb(List<AcpDtos.LineItemRef> lineItems, AcpDtos.Buyer buyer) {
        return create(lineItems, buyer);
    }

    /** 读取购物车原始明细，供结算会话复用 */
    public List<AcpDtos.LineItemRef> readLineItems(String cartId) {
        return readJson(mustGet(cartId).getLineItemsJson());
    }

    // ===== 内部实现 =====

    private AcpCart mustGet(String id) {
        AcpCart cart = cartRepository.findById(id)
                .orElseThrow(() -> AcpException.cartNotFound("购物车不存在：" + id));
        if (Boolean.TRUE.equals(cart.getCanceled())) {
            throw AcpException.cartNotFound("购物车已取消：" + id);
        }
        if (cart.getExpiresAt() != null && cart.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw AcpException.cartNotFound("购物车已过期：" + id);
        }
        return cart;
    }

    /** 明细规整：校验 quantity，quantity<=0 的条目剔除 */
    private List<AcpDtos.LineItemRef> normalize(List<AcpDtos.LineItemRef> items) {
        List<AcpDtos.LineItemRef> result = new ArrayList<>();
        if (items == null) {
            return result;
        }
        for (AcpDtos.LineItemRef it : items) {
            if (it == null || it.id() == null || it.id().isBlank()) {
                throw AcpException.invalidParams("line_items[].id 不能为空", "$.line_items[].id");
            }
            int qty = it.quantity() == null ? 1 : it.quantity();
            if (qty <= 0) {
                continue;
            }
            result.add(new AcpDtos.LineItemRef(it.id(), qty));
        }
        return result;
    }

    private AcpDtos.CartView toView(AcpCart cart) {
        List<AcpDtos.LineItemRef> refs = readJson(cart.getLineItemsJson());
        List<AcpDtos.CartLineItem> lineItems = new ArrayList<>();
        long subtotal = 0L;
        int index = 1;

        for (AcpDtos.LineItemRef ref : refs) {
            Product p = findProduct(ref.id());
            long unit = p == null ? 0L : AcpFeedService.priceInCents(p);
            long lineTotal = unit * ref.quantity();
            subtotal += lineTotal;
            lineItems.add(new AcpDtos.CartLineItem(
                    "li_" + index++,
                    new AcpDtos.CartItemProduct(
                            ref.id(),
                            p == null ? "商品已下架或不存在" : p.getName(),
                            unit),
                    ref.quantity(),
                    List.of(new AcpDtos.AmountEntry("subtotal", lineTotal))
            ));
        }

        List<AcpDtos.AmountEntry> totals = List.of(
                new AcpDtos.AmountEntry("subtotal", subtotal),
                new AcpDtos.AmountEntry("total", subtotal)
        );

        String base = properties.getPublicBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }

        return new AcpDtos.CartView(
                cart.getId(),
                lineItems,
                readBuyer(cart.getBuyerJson()),
                cart.getCurrency() == null ? "CNY" : cart.getCurrency(),
                totals,
                base + "/cart?acp_cart=" + cart.getId(),
                toIso(cart.getExpiresAt())
        );
    }

    /** 商品查找：不存在或不可售返回 null（购物车不因商品失效而报错，仅在明细中标示） */
    private Product findProduct(String rawId) {
        Long id = parseProductId(rawId);
        if (id == null) {
            return null;
        }
        Product p = productRepository.findById(id).orElse(null);
        if (p == null) {
            return null;
        }
        // 购物车允许保留已下架商品（估算用），但结算时会校验
        if (p.getStatus() == ProductStatus.OFF_SHELF && !Boolean.TRUE.equals(p.getAutoOffShelf())) {
            return p;
        }
        return p;
    }

    /** 解析 ACP 明细中的商品编号（兼容 SKU-12-黑色 形态），供 Web 端同步购物车复用 */
    public Long parseProductId(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        // 兼容 SKU 形态：SKU-12-黑色 → 12
        if (s.startsWith("SKU-")) {
            s = s.substring(4);
            int dash = s.indexOf('-');
            if (dash > 0) {
                s = s.substring(0, dash);
            }
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String writeJson(Object value) {
        try {
            return mapper.writeValueAsString(value == null ? null : value);
        } catch (Exception e) {
            return null;
        }
    }

    private List<AcpDtos.LineItemRef> readJson(String json) {
        if (json == null || json.isBlank() || "null".equals(json)) {
            return new ArrayList<>();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<AcpDtos.LineItemRef>>() {
            });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private AcpDtos.Buyer readBuyer(String json) {
        if (json == null || json.isBlank() || "null".equals(json)) {
            return null;
        }
        try {
            return mapper.readValue(json, AcpDtos.Buyer.class);
        } catch (Exception e) {
            return null;
        }
    }

    private String toIso(LocalDateTime time) {
        if (time == null) {
            return null;
        }
        return time.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of("UTC")).format(ISO);
    }

    private String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
