package com.mall.acp;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * ACP 统一错误对象：{ "type", "code", "message", "param" }。
 * 为 null 的字段不输出，保持响应干净。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AcpError(
        String type,
        String code,
        String message,
        @JsonProperty("param") String param
) {
}
