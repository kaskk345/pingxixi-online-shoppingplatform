package com.mall.acp;

import com.mall.entity.Product;
import com.mall.entity.enums.ProductStatus;
import com.mall.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 商品 feed 服务（阶段 1）：
 * 1. 分页返回商品，金额统一转「分」；
 * 2. 图片转成顾客浏览器可访问的绝对地址（不能用 localhost/内网，公网部署时改 mall.acp.public-base-url）；
 * 3. 依据商品名称/描述自动推断结构化 attributes，提升智能体检索命中率；
 * 4. SKU 粒度：变体（颜色/尺寸/规格）必须拆成独立商品 id 才能下单，这里对名称中带变体信息的商品
 *    输出 id=<商品id>-<变体码> 的稳定 SKU 标识，避免智能体把变体放进 attributes 无法指定规格。
 */
@Service
@RequiredArgsConstructor
public class AcpFeedService {

    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private final ProductRepository productRepository;
    private final AcpProperties properties;

    public AcpDtos.FeedResponse feed(int page, int size) {
        if (page < 1) {
            throw AcpException.invalidParams("page 必须大于等于 1", "$.query.page");
        }
        if (size < 1 || size > 100) {
            throw AcpException.invalidParams("size 取值范围为 1-100", "$.query.size");
        }

        // 售罄商品保留在 feed 中并真实标注 stock=0（协议允许二选一，这里选择真实披露）；
        // 已冻结 / 已下架（含手动下架）商品不属于可售商品，不进入 feed。
        List<Product> all = productRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(p -> p.getStatus() == ProductStatus.ON_SALE
                        || p.getStatus() == ProductStatus.RESTORED
                        || (p.getStatus() == ProductStatus.OFF_SHELF && Boolean.TRUE.equals(p.getAutoOffShelf())))
                .toList();

        int total = all.size();
        int from = Math.min((page - 1) * size, total);
        int to = Math.min(from + size, total);

        List<AcpDtos.FeedProduct> products = all.subList(from, to).stream()
                .map(this::toFeedProduct)
                .toList();
        return new AcpDtos.FeedResponse(page, size, total, products);
    }

    private AcpDtos.FeedProduct toFeedProduct(Product p) {
        return new AcpDtos.FeedProduct(
                String.valueOf(p.getId()),
                buildSku(p),
                p.getName(),
                toMinorUnits(p.getPrice()),
                p.getStock() == null ? 0 : p.getStock(),
                joinCategory(p),
                buildDescription(p),
                buildImages(p),
                buildAttributes(p),
                toIso(p.getCreatedAt()),
                toIso(p.getUpdatedAt() == null ? p.getCreatedAt() : p.getUpdatedAt())
        );
    }

    /** 金额（元）转「分」，四舍五入到整数 */
    public static long toMinorUnits(BigDecimal yuan) {
        if (yuan == null) {
            return 0L;
        }
        return yuan.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** SKU 编码：商品 id + 名称中的规格特征，保证同一变体标识稳定 */
    private String buildSku(Product p) {
        StringBuilder sb = new StringBuilder("SKU-").append(p.getId());
        String variant = extractVariant(p.getName());
        if (variant != null) {
            sb.append('-').append(variant);
        }
        return sb.toString();
    }

    /** 从名称中提取变体描述（颜色 / 容量 / 尺寸等），用于 SKU 与 attributes */
    private String extractVariant(String name) {
        if (name == null) {
            return null;
        }
        String[] tokens = name.split("[\\s·\\-—]+");
        List<String> hits = new ArrayList<>();
        for (String t : tokens) {
            if (t.matches(".*\\d+\\s*(ml|ML|L|G|g|kg|cm|mm|寸|码|件|只|个|支|片).*")
                    || t.matches("^(黑|白|红|蓝|绿|灰|粉|金|银|棕|米|藏青|卡其|透明)(色)?$")) {
                hits.add(t);
            }
        }
        return hits.isEmpty() ? null : String.join("_", hits);
    }

    private String joinCategory(Product p) {
        if (p.getCategoryL2() != null && !p.getCategoryL2().isBlank()) {
            return p.getCategory() == null ? p.getCategoryL2() : p.getCategory() + "/" + p.getCategoryL2();
        }
        return p.getCategory();
    }

    /** 描述补充结构化事实，智能体据此判断可发现性与购买决策 */
    private String buildDescription(Product p) {
        String base = p.getDescription() == null ? "" : p.getDescription().trim();
        StringBuilder sb = new StringBuilder(base);
        if (p.getStock() != null && p.getStock() > 0) {
            sb.append(sb.isEmpty() ? "" : "；").append("现货，库存 ").append(p.getStock()).append(" 件");
        } else {
            sb.append(sb.isEmpty() ? "" : "；").append("当前售罄，补货后可购买");
        }
        if (p.getCategory() != null) {
            sb.append("；分类：").append(joinCategory(p));
        }
        return sb.toString();
    }

    /** 图片 URL 数组：逗号分隔字段拆分为数组，并转绝对地址 */
    private List<String> buildImages(Product p) {
        List<String> result = new ArrayList<>();
        String raw = p.getImages();
        if (raw != null && !raw.isBlank()) {
            for (String s : raw.split(",")) {
                if (!s.isBlank()) {
                    result.add(absoluteUrl(s.trim()));
                }
            }
        }
        if (result.isEmpty() && p.getImageUrl() != null && !p.getImageUrl().isBlank()) {
            result.add(absoluteUrl(p.getImageUrl().trim()));
        }
        return result;
    }

    private String absoluteUrl(String url) {
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return url;
        }
        String base = properties.getPublicBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + (url.startsWith("/") ? url : "/" + url);
    }

    /**
     * 结构化属性：容量 / 颜色 / 材质 / 分类等，越结构化越容易被智能体检索到。
     * 说明：会改变商品实质的变体（颜色/尺寸）应拆成独立商品 id，这里仅做信息呈现。
     */
    private Object buildAttributes(Product p) {
        Map<String, Object> attrs = new LinkedHashMap<>();
        String text = (p.getName() == null ? "" : p.getName()) + " "
                + (p.getDescription() == null ? "" : p.getDescription());

        String capacity = match(text, "(\\d+(?:\\.\\d+)?)\\s*(ml|ML|毫升|L|升)");
        if (capacity != null) {
            attrs.put("容量", capacity);
        }
        String color = match(text, "(黑色|白色|红色|蓝色|绿色|灰色|银色|金色|粉色|棕色)");
        if (color != null) {
            attrs.put("颜色", color);
        }
        String material = match(text, "(316不锈钢|304不锈钢|不锈钢|陶瓷|黄铜|牛皮|真皮|棉|羊毛|玻璃|塑料|木质)");
        if (material != null) {
            attrs.put("材质", material);
        }
        if (p.getCategory() != null && !p.getCategory().isBlank()) {
            attrs.put("分类", joinCategory(p));
        }
        if (p.getCategoryL2() != null && !p.getCategoryL2().isBlank()) {
            attrs.put("二级分类", p.getCategoryL2());
        }
        attrs.put("库存状态", (p.getStock() != null && p.getStock() > 0) ? "有货" : "售罄");
        attrs.put("销量", p.getSales() == null ? 0 : p.getSales());
        if (p.getRating() != null) {
            attrs.put("评分", p.getRating());
        }
        attrs.put("货币", "CNY");
        return attrs;
    }

    private String match(String text, String regex) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    /** 本地时间转 ISO 8601 UTC 字符串 */
    private String toIso(LocalDateTime time) {
        if (time == null) {
            return null;
        }
        return time.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of("UTC"))
                .format(ISO);
    }

    /** 供结算会话复用：把商品转成协议明细行 */
    public static long priceInCents(Product p) {
        return toMinorUnits(p.getPrice());
    }
}
