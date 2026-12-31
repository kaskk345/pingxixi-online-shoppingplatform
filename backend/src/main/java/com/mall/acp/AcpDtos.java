package com.mall.acp;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * ACP 请求 / 响应结构集中定义，字段命名与《接入协议》保持一致（snake_case 通过 @JsonProperty 映射）。
 */
public final class AcpDtos {

    private AcpDtos() {
    }

    // ===== 通用 =====

    /** 买家标识：四个字段均可选 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Buyer(String id, String name, String email, String phone) {
    }

    /** 收货地址（complete 时可选传入） */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ShippingAddress(String recipient, String phone, String address) {
    }

    /** 加购 / 结算明细：可下单的最小单位是变体，此处 id 即商品 id */
    public record LineItemRef(String id, Integer quantity) {
    }

    // ===== 阶段 1：商品 feed =====

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FeedProduct(
            String id,
            String sku,
            String name,
            long price,
            int stock,
            String category,
            String description,
            List<String> images,
            Object attributes,
            @com.fasterxml.jackson.annotation.JsonProperty("created_at") String createdAt,
            @com.fasterxml.jackson.annotation.JsonProperty("updated_at") String updatedAt
    ) {
    }

    public record FeedResponse(int page, int size, long total, List<FeedProduct> products) {
    }

    // ===== 阶段 2：Cart =====

    public record CartItemProduct(String id, String name, long unit_amount) {
    }

    public record AmountEntry(String type, long amount) {
    }

    public record CartLineItem(String id, CartItemProduct item, int quantity, List<AmountEntry> totals) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CartView(
            String id,
            List<CartLineItem> line_items,
            Buyer buyer,
            String currency,
            List<AmountEntry> totals,
            String continue_url,
            String expires_at
    ) {
    }

    // ===== 阶段 3：Checkout Session =====

    public record SessionLineItem(String id, String name, int quantity, long unit_price, long line_total) {
    }

    public record LabelAmount(String label, long amount) {
    }

    public record SessionLink(String rel, String href) {
    }

    public record OrderRef(
            String id,
            @com.fasterxml.jackson.annotation.JsonProperty("checkout_session_id") String checkoutSessionId,
            @com.fasterxml.jackson.annotation.JsonProperty("permalink_url") String permalinkUrl
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CheckoutSessionView(
            String id,
            String status,
            String currency,
            List<SessionLineItem> line_items,
            List<LabelAmount> totals,
            List<Object> messages,
            List<SessionLink> links,
            OrderRef order
    ) {
    }

    // ===== 阶段 4：商家智能体 =====

    public record ChatHistoryItem(String role, String content) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ChatContext(
            @com.fasterxml.jackson.annotation.JsonProperty("product_id") String productId,
            List<ChatHistoryItem> history
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ChatRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("session_id") String sessionId,
            String question,
            ChatContext context
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ChatResponse(String answer, List<String> products) {
    }

    // ===== 发现文档 =====

    public record ProtocolInfo(String name, List<String> supported_versions) {
    }

    public record Capabilities(List<String> services) {
    }

    public record Endpoints(
            String product_feed,
            String carts,
            String checkout_sessions,
            String agent
    ) {
    }

    public record DiscoveryDocument(
            String name,
            ProtocolInfo protocol,
            List<String> transports,
            Capabilities capabilities,
            Endpoints endpoints
    ) {
    }
}
