package com.mall.agent;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 智能体接入配置（挑战 D · Agent+ / ACP 兼容）。
 *
 * <p>api-key 由我方生成，登记到平台「商家接入」页；平台调用时通过
 * {@code Authorization: Bearer <api-key>} 传递。生产环境请改为环境变量注入。</p>
 */
@Component
@ConfigurationProperties(prefix = "mall.agent")
@Getter
@Setter
public class AgentProperties {

    /** 平台调用我方接口所需的 API Key（Bearer token） */
    private String apiKey = "agent-demo-key-2026";

    /** 协议版本，写入 API-Version 头与发现文档 */
    private String version = "2026-11-19";

    /** 商城名称，出现在发现文档中 */
    private String name = "拼嘻嘻商城";

    /** 公网访问基地址（不带结尾斜杠），用于发现文档与商品图片的绝对 URL */
    private String publicBaseUrl = "http://localhost:8080";

    /** 每个调用方每分钟允许的请求数；<= 0 表示不限流 */
    private int rateLimitPerMinute = 120;
}
