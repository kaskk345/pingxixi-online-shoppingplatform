package com.mall.agent.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.mall.entity.Product;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ACP 商品视图（feed 单条）。
 *
 * <p>三点与内部模型的差异，都在这里一次性转换：</p>
 * <ul>
 *   <li><b>id 用字符串</b>：避免 JS 端 Long 精度丢失（2^53 问题）；</li>
 *   <li><b>price 用「分」</b>：内部是 BigDecimal 元，出口统一乘 100 取整；</li>
 *   <li><b>attributes 结构化</b>：内部只有 category/categoryL2，这里拼成键值对，
 *       让智能体能按自然语言检索。</li>
 * </ul>
 *
 * @param id         商品 ID（字符串形式）
 * @param sku        统一商品编码；当前商品域无变体，按 SKU-{id} 生成
 * @param price      售价，单位「分」
 * @param stock      当前库存，≥ 0
 * @param attributes 结构化属性，用于自然语言检索
 */
public record AgentProductView(
        String id,
        String sku,
        String name,
        long price,
        int stock,
        String category,
        String description,
        List<String> images,
        Map<String, Object> attributes,
        @JsonProperty("created_at") OffsetDateTime createdAt,
        @JsonProperty("updated_at") OffsetDateTime updatedAt) {

    public static AgentProductView of(Product product, String baseUrl) {
        return new AgentProductView(
                String.valueOf(product.getId()),
                "SKU-" + product.getId(),
                product.getName(),
                toCents(product.getPrice()),
                product.getStock() == null ? 0 : product.getStock(),
                product.getCategory(),
                product.getDescription(),
                images(product, baseUrl),
                attributes(product),
                toUtc(product.getCreatedAt()),
                toUtc(product.getUpdatedAt()));
    }

    /** 元 → 分：89.00 元得到 8900 */
    static long toCents(BigDecimal yuan) {
        if (yuan == null) {
            return 0L;
        }
        return yuan.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static List<String> images(Product product, String baseUrl) {
        List<String> list = new ArrayList<>();
        if (product.getImages() != null && !product.getImages().isBlank()) {
            for (String part : product.getImages().split(",")) {
                if (!part.isBlank()) {
                    list.add(part.trim());
                }
            }
        }
        if (list.isEmpty() && product.getImageUrl() != null && !product.getImageUrl().isBlank()) {
            list.add(product.getImageUrl().trim());
        }
        // 库内多为相对路径（/uploads/xxx.png），协议要求可访问的绝对地址，出口统一补全
        return list.stream().map(url -> absolute(url, baseUrl)).toList();
    }

    private static String absolute(String url, String baseUrl) {
        if (url == null || url.isBlank()) {
            return url;
        }
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return url;
        }
        String base = (baseUrl == null || baseUrl.isBlank()) ? "" : baseUrl.replaceAll("/+$", "");
        return url.startsWith("/") ? base + url : base + "/" + url;
    }

    private static Map<String, Object> attributes(Product product) {
        Map<String, Object> attrs = new LinkedHashMap<>();
        putIfPresent(attrs, "分类", product.getCategory());
        putIfPresent(attrs, "二级分类", product.getCategoryL2());
        putIfPresent(attrs, "评分", product.getRating());
        putIfPresent(attrs, "销量", product.getSales());
        return attrs;
    }

    private static void putIfPresent(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }

    /** 内部 LocalDateTime（服务器时区）→ UTC 的 ISO 8601 */
    private static OffsetDateTime toUtc(LocalDateTime time) {
        if (time == null) {
            return null;
        }
        return time.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC).toOffsetDateTime();
    }
}
