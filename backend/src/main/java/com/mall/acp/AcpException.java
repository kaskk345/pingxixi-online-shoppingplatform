package com.mall.acp;

import org.springframework.http.HttpStatus;

/**
 * ACP 协议异常：携带 HTTP 状态码、错误 type 与 code，由 {@link AcpExceptionHandler} 转为协议错误对象。
 *
 * 对齐《接入协议》第 7 节错误表：
 * 401 UNAUTHORIZED / 400 INVALID_PARAMS / 404 PRODUCT_NOT_FOUND / 409 STOCK_NOT_ENOUGH /
 * 404 SESSION_NOT_FOUND / 404 CART_NOT_FOUND / 409 ORDER_ALREADY_EXISTS / 405 SESSION_NOT_CANCELABLE /
 * 500 INTERNAL_ERROR
 */
public class AcpException extends RuntimeException {

    private final HttpStatus status;
    private final String type;
    private final String code;
    private final String param;

    public AcpException(HttpStatus status, String type, String code, String message, String param) {
        super(message);
        this.status = status;
        this.type = type;
        this.code = code;
        this.param = param;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getType() {
        return type;
    }

    public String getCode() {
        return code;
    }

    public String getParam() {
        return param;
    }

    // ===== 常用错误快捷构造 =====

    public static AcpException unauthorized(String message) {
        return new AcpException(HttpStatus.UNAUTHORIZED, "invalid_request", "UNAUTHORIZED", message, "$.headers.Authorization");
    }

    public static AcpException invalidParams(String message, String param) {
        return new AcpException(HttpStatus.BAD_REQUEST, "invalid_request", "INVALID_PARAMS", message, param);
    }

    public static AcpException productNotFound(String message) {
        return new AcpException(HttpStatus.NOT_FOUND, "invalid_request", "PRODUCT_NOT_FOUND", message, "$.line_items");
    }

    /** 智能体场景：商品来自 context.product_id，错误位置需指向该字段 */
    public static AcpException productNotFound(String message, String param) {
        return new AcpException(HttpStatus.NOT_FOUND, "invalid_request", "PRODUCT_NOT_FOUND", message, param);
    }

    public static AcpException stockNotEnough(String message, String param) {
        return new AcpException(HttpStatus.CONFLICT, "invalid_request", "STOCK_NOT_ENOUGH", message, param);
    }

    public static AcpException sessionNotFound(String message) {
        return new AcpException(HttpStatus.NOT_FOUND, "invalid_request", "SESSION_NOT_FOUND", message, "$.id");
    }

    public static AcpException cartNotFound(String message) {
        return new AcpException(HttpStatus.NOT_FOUND, "invalid_request", "CART_NOT_FOUND", message, "$.id");
    }

    public static AcpException sessionNotCancelable(String message) {
        return new AcpException(HttpStatus.METHOD_NOT_ALLOWED, "invalid_request", "SESSION_NOT_CANCELABLE", message, "$.status");
    }

    public static AcpException internalError(String message) {
        return new AcpException(HttpStatus.INTERNAL_SERVER_ERROR, "processing_error", "INTERNAL_ERROR", message, null);
    }
}
