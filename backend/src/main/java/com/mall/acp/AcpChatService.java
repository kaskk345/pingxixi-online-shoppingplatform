package com.mall.acp;

import com.mall.entity.Product;
import com.mall.entity.enums.ProductStatus;
import com.mall.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 商家智能体服务（阶段 4）：
 * 回答 feed 覆盖不到的深度问题（定制、售后、规格细节）。
 *
 * 设计要点：
 * 1. 必须实际接入国产大模型（默认 DeepSeek），纯规则实现不能通过阶段 4 验收；
 * 2. 在模型之上叠加轻量 RAG：把商品档案（名称、描述、价格、库存、分类、属性）拼进上下文；
 * 3. 模型不可用（未配 Key / 超时 / 异常）时降级为基于商品事实的规则回答，保证接口不报错；
 * 4. 商家智能体不直接面向顾客下单——下单统一由平台智能体调结算接口完成。
 */
@Service
@RequiredArgsConstructor
public class AcpChatService {

    private final AcpLlmClient llmClient;
    private final ProductRepository productRepository;

    public AcpDtos.ChatResponse chat(AcpDtos.ChatRequest req) {
        if (req == null || req.question() == null || req.question().isBlank()) {
            throw AcpException.invalidParams("question 不能为空", "$.question");
        }

        String productId = req.context() == null ? null : req.context().productId();
        Product product = resolveProduct(productId);

        // 组装上下文消息：历史对话 + 当前问题
        List<AcpDtos.ChatHistoryItem> messages = new ArrayList<>();
        if (req.context() != null && req.context().history() != null) {
            messages.addAll(req.context().history());
        }
        messages.add(new AcpDtos.ChatHistoryItem("user", req.question()));

        String answer = llmClient.chat(buildSystemPrompt(product), messages);
        if (answer == null || answer.isBlank()) {
            answer = ruleBasedAnswer(req.question(), product);
        }

        List<String> products = product == null ? List.of() : List.of(String.valueOf(product.getId()));
        return new AcpDtos.ChatResponse(answer.trim(), products);
    }

    /** 商品查找：支持纯数字 id 与 SKU-<id>-<变体> 两种形态 */
    private Product resolveProduct(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        String s = rawId.trim();
        if (s.startsWith("SKU-")) {
            s = s.substring(4);
            int dash = s.indexOf('-');
            if (dash > 0) {
                s = s.substring(0, dash);
            }
        }
        try {
            Long id = Long.parseLong(s);
            Product p = productRepository.findById(id).orElse(null);
            if (p == null) {
                throw AcpException.productNotFound("商品不存在：" + rawId, "$.context.product_id");
            }
            return p;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 系统提示词：约束回答风格、注入商品档案、明确不越权承诺 */
    private String buildSystemPrompt(Product p) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是「").append("小组3·商城").append("」的商家智能体，负责回答顾客在购物对话中提出的深度问题。\n");
        sb.append("回答要求：\n");
        sb.append("1. 用中文、简洁口语化，控制在 3-5 句以内，不要使用 Markdown 标题。\n");
        sb.append("2. 定制类问题说明工期与收费规则；售后类说明退换货流程；规格类给出材质、容量、尺寸等具体参数。\n");
        sb.append("3. 只依据下面提供的商品档案回答，档案里没有的信息不要编造，可以说「建议回商城页面确认或联系客服」。\n");
        sb.append("4. 你只负责答疑，不要承诺替顾客下单；下单由顾客在对话中完成。\n");
        if (p != null) {
            sb.append("\n【商品档案】\n");
            sb.append("商品ID：").append(p.getId()).append("\n");
            sb.append("名称：").append(p.getName()).append("\n");
            if (p.getCategory() != null) {
                sb.append("分类：").append(p.getCategory());
                if (p.getCategoryL2() != null) {
                    sb.append(" / ").append(p.getCategoryL2());
                }
                sb.append("\n");
            }
            sb.append("价格：").append(p.getPrice()).append(" 元\n");
            sb.append("库存：").append(p.getStock() == null ? 0 : p.getStock()).append(" 件\n");
            sb.append("可售状态：").append(p.getStatus().buyable() ? "在售" : "暂不可售").append("\n");
            if (p.getDescription() != null) {
                sb.append("描述：").append(p.getDescription()).append("\n");
            }
        }
        return sb.toString();
    }

    /**
     * 规则兜底：模型不可用时的回答。
     * 使用商品档案中的事实字段拼装，覆盖定制、售后、规格三类典型问题。
     */
    private String ruleBasedAnswer(String question, Product p) {
        String q = question == null ? "" : question;
        String name = p == null ? "该商品" : "「" + p.getName() + "」";

        if (containsAny(q, "售后", "退货", "退款", "换货", "保修")) {
            return name + "支持售后申请：" + "收到货后可在「我的订单」里对单件商品提交售后，填写问题和图片，"
                    + "商家会在线协商，处理结果支持退货、退款或驳回；退款会原路退回支付渠道。";
        }
        if (containsAny(q, "定制", "刻字", "刻名", "印字", "改色", "加logo", "定制款")) {
            if (p != null && p.getDescription() != null && p.getDescription().contains("定制")) {
                return name + "支持定制。" + "定制件属于人工制作，工期会在原制作周期上顺延，"
                        + "定制内容与收货信息请在商城页面下单时备注，确认稿样后再进入制作。";
            }
            return name + "目前以现货规格为准，暂不支持刻字或改色定制。"
                    + "如果你需要定制，建议回商城页面查看是否标注「支持定制」，或联系卖家确认。";
        }
        if (containsAny(q, "材质", "规格", "尺寸", "容量", "多大", "多重", "保温", "参数", "颜色")) {
            StringBuilder sb = new StringBuilder();
            sb.append(name);
            if (p != null) {
                sb.append("参考信息：");
                if (p.getCategory() != null) {
                    sb.append("分类 ").append(p.getCategory());
                    if (p.getCategoryL2() != null) {
                        sb.append("/").append(p.getCategoryL2());
                    }
                    sb.append("；");
                }
                sb.append("售价 ").append(p.getPrice()).append(" 元；");
                sb.append("当前库存 ").append(p.getStock() == null ? 0 : p.getStock()).append(" 件。");
                if (p.getDescription() != null && !p.getDescription().isBlank()) {
                    sb.append("商品描述：").append(p.getDescription());
                }
            }
            return sb.toString();
        }
        if (containsAny(q, "有没有货", "有货", "库存", "能买", "还有")) {
            if (p == null) {
                return "商品库存会实时变化，建议在商城页面查看当前可售数量。";
            }
            int stock = p.getStock() == null ? 0 : p.getStock();
            return stock > 0
                    ? name + "当前有货，可售库存 " + stock + " 件，售价 " + p.getPrice() + " 元。"
                    : name + "当前售罄，补货后可购买，建议先收藏，补货时在商城页面下单。";
        }
        if (p != null) {
            return name + "售价 " + p.getPrice() + " 元，当前可售 " + (p.getStock() == null ? 0 : p.getStock())
                    + " 件。" + (p.getDescription() == null ? "" : p.getDescription())
                    + "如需了解定制、售后或更细的规格，可以继续问我。";
        }
        return "这个问题我需要更多信息才能准确回答，可以在对话里说一下具体商品，或者回商城页面查看商品详情。";
    }

    private boolean containsAny(String text, String... keys) {
        for (String k : keys) {
            if (text.contains(k)) {
                return true;
            }
        }
        return false;
    }
}
