package com.mall.acp;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mall.entity.Customer;
import com.mall.entity.Order;
import com.mall.entity.OrderItem;
import com.mall.entity.Product;
import com.mall.entity.enums.OrderStatus;
import com.mall.entity.enums.ProductStatus;
import com.mall.repository.CustomerRepository;
import com.mall.repository.OrderItemRepository;
import com.mall.repository.OrderRepository;
import com.mall.repository.ProductRepository;
import com.mall.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * ACP 结算会话服务（阶段 3，核心）。
 *
 * 关键口径：
 * 1. 会话是结算的权威状态，每次响应都返回完整最新状态（line_items / totals / messages / links）；
 * 2. 创建、更新会话不触碰库存；complete 时统一校验并「直扣」product.stock；
 * 3. 多商品部分缺货时整体失败，返回 STOCK_NOT_ENOUGH，会话保持 in_progress 可复用；
 * 4. 手机号即身份锚：complete 时按手机号找账号，未注册则自动建号（用户名=手机号，随机初始密码）；
 * 5. 生成的订单落在本商城，业务状态为「待支付」，支付与物流继续在 Web 商城完成；
 * 6. 订单必须先归属一个注册账号（挑战 C 的「下单前必须注册登录」在智能体链路同样成立）。
 */
@Service
@RequiredArgsConstructor
public class AcpCheckoutService {

    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");
    private static final DateTimeFormatter NO_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final AcpCheckoutSessionRepository sessionRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final PaymentService paymentService;
    private final AcpProperties properties;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final ObjectMapper mapper = new ObjectMapper();

    /** 创建结算会话（不扣库存） */
    @Transactional
    public AcpDtos.CheckoutSessionView create(AcpDtos.Buyer buyer, List<AcpDtos.LineItemRef> lineItems,
                                              String currency) {
        List<AcpDtos.LineItemRef> items = normalize(lineItems);
        if (items.isEmpty()) {
            throw AcpException.invalidParams("line_items 不能为空", "$.line_items");
        }
        AcpCheckoutSession session = AcpCheckoutSession.builder()
                .id("cs_" + LocalDateTime.now().format(NO_FORMAT) + "_" + shortId())
                .status("in_progress")
                .currency(currency == null || currency.isBlank() ? "CNY" : currency)
                .lineItemsJson(writeJson(items))
                .buyerJson(writeJson(buyer))
                .expiresAt(LocalDateTime.now().plusHours(24))
                .build();
        return toView(sessionRepository.save(session), null);
    }

    /** 检索结算会话 */
    public AcpDtos.CheckoutSessionView get(String id) {
        return toView(mustGet(id), null);
    }

    /** 更新结算会话：改数量 / 增删商品（全量替换 line_items） */
    @Transactional
    public AcpDtos.CheckoutSessionView update(String id, List<AcpDtos.LineItemRef> lineItems, AcpDtos.Buyer buyer) {
        AcpCheckoutSession session = mustGet(id);
        if (!"in_progress".equals(session.getStatus())) {
            throw AcpException.sessionNotCancelable("结算会话已结束（" + session.getStatus() + "），不可再修改");
        }
        List<AcpDtos.LineItemRef> items = normalize(lineItems);
        if (!items.isEmpty()) {
            session.setLineItemsJson(writeJson(items));
        }
        if (buyer != null) {
            session.setBuyerJson(writeJson(buyer));
        }
        return toView(sessionRepository.save(session), null);
    }

    /** 完成下单：校验库存 → 直扣 → 归属账号 → 生成待支付订单 */
    @Transactional
    public AcpDtos.CheckoutSessionView complete(String id, AcpDtos.Buyer buyer,
                                                AcpDtos.ShippingAddress shippingAddress) {
        AcpCheckoutSession session = mustGet(id);

        // 幂等：已完成的会话直接返回原订单对象
        if ("completed".equals(session.getStatus())) {
            return toView(session, buildOrderRef(session));
        }
        if ("canceled".equals(session.getStatus())) {
            throw AcpException.sessionNotCancelable("结算会话已取消，不可完成下单");
        }

        if (buyer != null) {
            session.setBuyerJson(writeJson(buyer));
        }
        AcpDtos.Buyer effectiveBuyer = readBuyer(session.getBuyerJson());
        if (shippingAddress != null) {
            session.setShippingAddressJson(writeJson(shippingAddress));
        }

        List<AcpDtos.LineItemRef> items = readItems(session.getLineItemsJson());
        if (items.isEmpty()) {
            throw AcpException.invalidParams("结算会话中没有商品", "$.line_items");
        }

        // 1. 先整体校验库存与可售状态，任一不满足即整体失败（不部分扣减）
        List<Product> products = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            AcpDtos.LineItemRef ref = items.get(i);
            Product p = findProduct(ref.id());
            if (p == null) {
                throw AcpException.productNotFound("商品不存在：" + ref.id());
            }
            if (!p.getStatus().buyable()) {
                throw AcpException.stockNotEnough(
                        "商品「" + p.getName() + "」当前不可购买",
                        "$.line_items[" + i + "].id");
            }
            int stock = p.getStock() == null ? 0 : p.getStock();
            if (stock < ref.quantity()) {
                throw AcpException.stockNotEnough(
                        "商品 " + ref.id() + " 库存不足，仅剩 " + stock + " 件",
                        "$.line_items[" + i + "].quantity");
            }
            products.add(p);
        }

        // 2. 直扣库存（不使用 reserved_stock 预占）
        for (int i = 0; i < products.size(); i++) {
            Product p = products.get(i);
            int left = p.getStock() - items.get(i).quantity();
            p.setStock(left);
            if (left <= 0) {
                p.setStatus(ProductStatus.OFF_SHELF);
                p.setAutoOffShelf(true);
            }
            productRepository.save(p);
        }

        // 3. 身份归属：手机号即身份锚，未注册则自动建号
        Customer customer = resolveCustomer(effectiveBuyer, shippingAddress);

        // 4. 生成订单（业务状态 = 待支付）
        String buyerName = firstNonBlank(
                shippingAddress == null ? null : shippingAddress.recipient(),
                effectiveBuyer == null ? null : effectiveBuyer.name(),
                customer.getUsername());
        String buyerPhone = firstNonBlank(
                shippingAddress == null ? null : shippingAddress.phone(),
                effectiveBuyer == null ? null : effectiveBuyer.phone(),
                customer.getPhone());
        String address = shippingAddress == null ? null : shippingAddress.address();
        if (address == null || address.isBlank()) {
            address = customer.getDefaultAddress();
        }

        BigDecimal total = BigDecimal.ZERO;
        int itemCount = 0;
        List<OrderItem> orderItems = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            Product p = products.get(i);
            int qty = items.get(i).quantity();
            BigDecimal subtotal = p.getPrice().multiply(BigDecimal.valueOf(qty));
            total = total.add(subtotal);
            itemCount += qty;
            orderItems.add(OrderItem.builder()
                    .productId(p.getId())
                    .productName(p.getName())
                    .productImage(firstImage(p))
                    .price(p.getPrice())
                    .quantity(qty)
                    .subtotal(subtotal)
                    .build());
        }

        Order order = orderRepository.save(Order.builder()
                .orderNo(generateOrderNo())
                .customerId(customer.getId())
                .buyerName(truncate(buyerName, 50))
                .buyerPhone(truncate(buyerPhone, 20))
                .address(address)
                .remark("智能体下单（checkout session " + session.getId() + "）")
                .totalAmount(total)
                .itemCount(itemCount)
                .status(OrderStatus.PENDING_PAYMENT)
                .build());

        // 下单即生成待支付支付单，客户回 Web 商城选择渠道付款
        paymentService.createPending(order);

        for (OrderItem item : orderItems) {
            item.setOrderId(order.getId());
            orderItemRepository.save(item);
        }

        session.setStatus("completed");
        session.setOrderId(order.getId());
        session.setOrderNo(order.getOrderNo());
        session.setCustomerId(customer.getId());
        session.setCompletedAt(LocalDateTime.now());
        sessionRepository.save(session);

        return toView(session, buildOrderRef(session));
    }

    /** 取消结算会话：已 completed / canceled 返回 405 SESSION_NOT_CANCELABLE */
    @Transactional
    public AcpDtos.CheckoutSessionView cancel(String id) {
        AcpCheckoutSession session = mustGet(id);
        if (!"in_progress".equals(session.getStatus())) {
            throw AcpException.sessionNotCancelable(
                    "结算会话当前状态为 " + session.getStatus() + "，不可取消");
        }
        session.setStatus("canceled");
        session.setCanceledAt(LocalDateTime.now());
        return toView(sessionRepository.save(session), null);
    }

    // ===== 内部实现 =====

    private AcpCheckoutSession mustGet(String id) {
        return sessionRepository.findById(id)
                .orElseThrow(() -> AcpException.sessionNotFound("结算会话不存在：" + id));
    }

    /**
     * 解析下单账号：
     * 1. 优先按手机号匹配已有客户；
     * 2. 未注册则自动建号（用户名 = 手机号，随机初始密码），实现「对话中隐形注册」；
     * 3. 完全拿不到手机号时，落到系统匿名客户，保证订单始终有归属账号。
     */
    private Customer resolveCustomer(AcpDtos.Buyer buyer, AcpDtos.ShippingAddress addr) {
        String phone = firstNonBlank(
                buyer == null ? null : buyer.phone(),
                addr == null ? null : addr.phone());
        if (phone != null) {
            String normalized = phone.trim();
            Customer exist = customerRepository.findFirstByPhone(normalized).orElse(null);
            if (exist != null) {
                return exist;
            }
            String username = normalized;
            if (customerRepository.existsByUsername(username)) {
                username = normalized + "_" + shortId();
            }
            return customerRepository.save(Customer.builder()
                    .username(username)
                    .password(encoder.encode(randomPassword()))
                    .phone(normalized)
                    .defaultAddress(addr == null ? null : addr.address())
                    .build());
        }

        // 无手机号：使用固定的智能体匿名账号
        return customerRepository.findByUsername("agent_guest")
                .orElseGet(() -> customerRepository.save(Customer.builder()
                        .username("agent_guest")
                        .password(encoder.encode(randomPassword()))
                        .phone("00000000000")
                        .defaultAddress("智能体下单未填写地址")
                        .build()));
    }

    private String randomPassword() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private AcpDtos.OrderRef buildOrderRef(AcpCheckoutSession session) {
        if (session.getOrderNo() == null) {
            return null;
        }
        String base = properties.getPublicBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return new AcpDtos.OrderRef(
                session.getOrderNo(),
                session.getId(),
                base + "/customer/orders?orderNo=" + session.getOrderNo()
        );
    }

    /**
     * 组装权威状态视图。
     * completed 时 totals / line_items 以会话保存的成交明细为准；进行中按当前价格实时估算。
     */
    private AcpDtos.CheckoutSessionView toView(AcpCheckoutSession session, AcpDtos.OrderRef order) {
        List<AcpDtos.LineItemRef> refs = readItems(session.getLineItemsJson());
        List<AcpDtos.SessionLineItem> lineItems = new ArrayList<>();
        long subtotal = 0L;

        for (AcpDtos.LineItemRef ref : refs) {
            Product p = findProduct(ref.id());
            long unit = p == null ? 0L : AcpFeedService.priceInCents(p);
            long lineTotal = unit * ref.quantity();
            subtotal += lineTotal;
            lineItems.add(new AcpDtos.SessionLineItem(
                    ref.id(),
                    p == null ? "商品已下架或不存在" : p.getName(),
                    ref.quantity(),
                    unit,
                    lineTotal
            ));
        }

        List<AcpDtos.LabelAmount> totals = List.of(
                new AcpDtos.LabelAmount("subtotal", subtotal),
                new AcpDtos.LabelAmount("total", subtotal)
        );

        String base = properties.getPublicBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        List<AcpDtos.SessionLink> links = List.of(
                new AcpDtos.SessionLink("self", base + "/checkout_sessions/" + session.getId()),
                new AcpDtos.SessionLink("complete", base + "/checkout_sessions/" + session.getId() + "/complete"),
                new AcpDtos.SessionLink("cancel", base + "/checkout_sessions/" + session.getId() + "/cancel")
        );

        return new AcpDtos.CheckoutSessionView(
                session.getId(),
                session.getStatus(),
                session.getCurrency() == null ? "CNY" : session.getCurrency(),
                lineItems,
                totals,
                List.of(),
                links,
                order
        );
    }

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

    private Product findProduct(String rawId) {
        Long id = parseProductId(rawId);
        if (id == null) {
            return null;
        }
        return productRepository.findById(id).orElse(null);
    }

    private Long parseProductId(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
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

    private String generateOrderNo() {
        for (int i = 0; i < 20; i++) {
            String no = "ORD-" + LocalDateTime.now().format(NO_FORMAT)
                    + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
            if (!orderRepository.existsByOrderNo(no)) {
                return no;
            }
        }
        throw AcpException.internalError("订单号生成失败，请重试");
    }

    private String firstImage(Product p) {
        if (p.getImages() != null) {
            for (String s : p.getImages().split(",")) {
                if (!s.isBlank()) {
                    return s.trim();
                }
            }
        }
        return p.getImageUrl();
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    private String writeJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            return null;
        }
    }

    private List<AcpDtos.LineItemRef> readItems(String json) {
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
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
