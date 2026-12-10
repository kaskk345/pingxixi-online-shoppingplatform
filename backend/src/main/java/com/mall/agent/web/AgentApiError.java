package com.mall.agent.web;

/**
 * ACP 错误对象：{ type, code, message, param }。
 *
 * <p>注意：智能体接口不使用 {@code Result} 包装，直接返回本对象，
 * 否则平台按协议解析会失败。</p>
 *
 * @param type    ACP 错误类型：invalid_request / request_not_idempotent / processing_error
 * @param code    具体错误码，如 UNAUTHORIZED / INVALID_PARAMS / PRODUCT_NOT_FOUND
 * @param message 人类可读的描述
 * @param param   出错参数（JSONPath 风格），无则为 null
 */
public record AgentApiError(String type, String code, String message, String param) {

    public static AgentApiError unauthorized() {
        return new AgentApiError("invalid_request", "UNAUTHORIZED",
                "鉴权失败：Authorization 需为 Bearer <api-key>", "Authorization");
    }

    public static AgentApiError invalidParams(String message, String param) {
        return new AgentApiError("invalid_request", "INVALID_PARAMS", message, param);
    }

    public static AgentApiError notFound(String code, String message, String param) {
        return new AgentApiError("invalid_request", code, message, param);
    }

    public static AgentApiError rateLimited(long retryAfterSeconds) {
        return new AgentApiError("processing_error", "RATE_LIMITED",
                "调用过于频繁，请 " + retryAfterSeconds + " 秒后重试", null);
    }

    public static AgentApiError internal() {
        return new AgentApiError("processing_error", "INTERNAL_ERROR", "服务器内部错误", null);
    }
}
