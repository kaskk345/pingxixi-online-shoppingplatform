package com.mall.agent.web;

/**
 * 智能体接口的资源不存在异常。
 *
 * <p>与 {@code BizException} 区分开：后者的语义是"参数非法"（400），
 * 而商品不存在要返回 404，否则平台会把它当成请求错误反复重试。</p>
 */
public class AgentNotFoundException extends RuntimeException {

    private final String code;
    private final String param;

    public AgentNotFoundException(String code, String message, String param) {
        super(message);
        this.code = code;
        this.param = param;
    }

    public String getCode() {
        return code;
    }

    public String getParam() {
        return param;
    }
}
