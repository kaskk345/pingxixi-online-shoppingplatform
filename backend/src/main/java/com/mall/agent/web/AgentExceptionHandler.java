package com.mall.agent.web;

import com.mall.common.BizException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/**
 * 只作用于 {@code com.mall.agent} 包的异常处理，保证智能体接口返回 ACP 错误对象，
 * 而不是 Web 端的 {@code Result} 包装。
 *
 * <p>优先级高于全局 {@code GlobalExceptionHandler}，避免被它先捕获。</p>
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.mall.agent")
public class AgentExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ResponseEntity<AgentApiError> handleBiz(BizException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(AgentApiError.invalidParams(e.getMessage(), null));
    }

    /** 商品不存在 → 404，平台据此放弃该 sku，不再重试 */
    @ExceptionHandler(AgentNotFoundException.class)
    public ResponseEntity<AgentApiError> handleNotFound(AgentNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(AgentApiError.notFound(e.getCode(), e.getMessage(), e.getParam()));
    }

    /**
     * 框架层参数错误必须归到 400，而不是 500。
     *
     * <p>{@code /api/agent/products/abc} 这种请求进不到 Controller，
     * 如果落进兜底分支就会变成"服务端故障"，平台会重试并掩盖真实原因。</p>
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<AgentApiError> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        String message = "参数 " + e.getName() + " 取值非法：" + e.getValue();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(AgentApiError.invalidParams(message, e.getName()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<AgentApiError> handleMissingParam(MissingServletRequestParameterException e) {
        String message = "缺少必填参数：" + e.getParameterName();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(AgentApiError.invalidParams(message, e.getParameterName()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<AgentApiError> handleInvalidBody(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + " " + err.getDefaultMessage())
                .collect(Collectors.joining("; "));
        String param = e.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField())
                .findFirst()
                .orElse(null);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(AgentApiError.invalidParams(message.isBlank() ? "请求体参数非法" : message, param));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<AgentApiError> handleOther(Exception e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(AgentApiError.internal());
    }
}
