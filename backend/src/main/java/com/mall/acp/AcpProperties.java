package com.mall.acp;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * ACP 接入配置：商户 key、协议版本、对外基础地址、商家智能体（大模型）参数。
 * 全部通过 application.yml 中 mall.acp.* 配置，便于登记到平台「商家注册表」。
 */
@Data
@Component
@ConfigurationProperties(prefix = "mall.acp")
public class AcpProperties {

    /** 商户鉴权 key：由本组生成，平台调用时放在 Authorization: Bearer 后 */
    private String apiKey = "mall-acp-key-change-me";

    /** 课程统一协议版本 */
    private String protocolVersion = "2026-11-19";

    /** 商城对外基础地址：用于拼图片绝对地址、订单 permalink。公网部署时改成真实域名 */
    private String publicBaseUrl = "http://localhost:8080";

    /** 发现文档里的商城名称 */
    private String merchantName = "小组3·商城";

    /** 小组编号 */
    private String group = "group-3";

    /** 能力标签 */
    private String[] capabilities = new String[]{"商品咨询", "定制", "售后"};

    /** 商家智能体：是否启用大模型（关闭时走规则兜底，仅用于本地调试） */
    private boolean llmEnabled = true;

    /** 大模型 API Base（OpenAI 兼容协议，DeepSeek 默认 https://api.deepseek.com） */
    private String llmBaseUrl = "https://api.deepseek.com";

    /** 大模型 API Key：由学生自行申请，未配置时自动降级为规则回答 */
    private String llmApiKey = "";

    /** 模型名称 */
    private String llmModel = "deepseek-chat";

    /** 单次调用超时（毫秒），建议不超过 10 秒 */
    private int llmTimeoutMs = 9000;

    /** 是否要求所有接口带 API-Version 头（关闭便于本地用浏览器直接调试） */
    private boolean requireApiVersion = true;
}
