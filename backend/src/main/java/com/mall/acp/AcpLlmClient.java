package com.mall.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * 商家智能体的大模型客户端：走 OpenAI 兼容协议，默认对接 DeepSeek（国产大模型）。
 *
 * 说明：
 * 1. 模型与 API Key 由学生自行申请，配置在 mall.acp.llm-*；
 * 2. 未配置 Key 或调用异常时，由 {@link AcpChatService} 降级为基于商品信息的规则回答，保证接口不中断；
 * 3. 单次调用超时受 mall.acp.llm-timeout-ms 控制（建议 ≤ 10 秒）。
 */
@Component
@RequiredArgsConstructor
public class AcpLlmClient {

    private final AcpProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();

    /** 模型是否可用（既启用又配置了 Key） */
    public boolean available() {
        return properties.isLlmEnabled()
                && properties.getLlmApiKey() != null
                && !properties.getLlmApiKey().isBlank();
    }

    /**
     * 发送一次对话补全请求。
     *
     * @param systemPrompt 系统提示词
     * @param messages     历史对话与当前问题，元素为 {role, content}
     * @return 模型回答文本；失败返回 null，由调用方降级
     */
    public String chat(String systemPrompt, List<AcpDtos.ChatHistoryItem> messages) {
        if (!available()) {
            return null;
        }
        try {
            String base = properties.getLlmBaseUrl();
            if (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            String url = base + "/chat/completions";

            ObjectNode body = mapper.createObjectNode();
            body.put("model", properties.getLlmModel());
            body.put("temperature", 0.3);
            body.put("max_tokens", 600);
            ArrayNode arr = body.putArray("messages");
            if (systemPrompt != null && !systemPrompt.isBlank()) {
                ObjectNode sys = arr.addObject();
                sys.put("role", "system");
                sys.put("content", systemPrompt);
            }
            if (messages != null) {
                for (AcpDtos.ChatHistoryItem m : messages) {
                    if (m == null || m.content() == null) {
                        continue;
                    }
                    ObjectNode node = arr.addObject();
                    node.put("role", normalizeRole(m.role()));
                    node.put("content", m.content());
                }
            }

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(properties.getLlmTimeoutMs()))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofMillis(properties.getLlmTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + properties.getLlmApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(
                            mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() / 100 != 2) {
                return null;
            }
            JsonNode root = mapper.readTree(response.body());
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            return content.isMissingNode() || content.isNull() ? null : content.asText();
        } catch (Exception e) {
            // 网络 / 超时 / 解析异常一律降级，不把异常抛给平台智能体
            return null;
        }
    }

    private String normalizeRole(String role) {
        if ("assistant".equalsIgnoreCase(role) || "system".equalsIgnoreCase(role)) {
            return role.toLowerCase();
        }
        return "user";
    }
}
