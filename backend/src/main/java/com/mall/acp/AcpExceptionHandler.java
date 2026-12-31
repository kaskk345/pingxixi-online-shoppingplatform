package com.mall.acp;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * ACP 协议异常处理：把 {@link AcpException} 转为协议规定的错误对象与 HTTP 状态码。
 * 仅作用于 ACP 控制器所在的包；Web 商城既有接口仍走 GlobalExceptionHandler，互不影响。
 */
@RestControllerAdvice(basePackages = "com.mall.acp")
public class AcpExceptionHandler {

    @ExceptionHandler(AcpException.class)
    public ResponseEntity<AcpError> handle(AcpException e) {
        return ResponseEntity.status(e.getStatus())
                .body(new AcpError(e.getType(), e.getCode(), e.getMessage(), e.getParam()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<AcpError> handleOther(Exception e) {
        return ResponseEntity.status(500)
                .body(new AcpError("processing_error", "INTERNAL_ERROR",
                        "服务器内部错误：" + e.getMessage(), null));
    }
}
