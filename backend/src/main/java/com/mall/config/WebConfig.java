package com.mall.config;

import com.mall.agent.web.AgentAuthInterceptor;
import com.mall.auth.AuthInterceptor;
import com.mall.auth.CustomerInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final CustomerInterceptor customerInterceptor;
    private final AgentAuthInterceptor agentAuthInterceptor;

    @Value("${mall.upload-dir:uploads}")
    private String uploadDir;

    public WebConfig(AuthInterceptor authInterceptor,
                     CustomerInterceptor customerInterceptor,
                     AgentAuthInterceptor agentAuthInterceptor) {
        this.authInterceptor = authInterceptor;
        this.customerInterceptor = customerInterceptor;
        this.agentAuthInterceptor = agentAuthInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/seller/**")
                .excludePathPatterns("/api/seller/login");
        registry.addInterceptor(customerInterceptor)
                .addPathPatterns("/api/customer/**")
                .excludePathPatterns("/api/customer/login", "/api/customer/register",
                        // 支付宝异步通知由支付宝服务器发起，不带客户 token
                        "/api/customer/payments/alipay/notify");
        // 智能体接口走独立的 Bearer 鉴权；发现文档 /.well-known/acp.json 不在拦截范围内
        registry.addInterceptor(agentAuthInterceptor)
                .addPathPatterns("/api/agent/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String abs = Paths.get(uploadDir).toAbsolutePath().toString();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations("file:" + abs + "/");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("*")
                .allowedHeaders("*");
    }
}
