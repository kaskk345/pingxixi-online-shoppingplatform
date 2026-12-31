package com.mall.config;

import com.mall.acp.AcpProtocolInterceptor;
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
    private final AcpProtocolInterceptor acpProtocolInterceptor;

    @Value("${mall.upload-dir:uploads}")
    private String uploadDir;

    public WebConfig(AuthInterceptor authInterceptor, CustomerInterceptor customerInterceptor,
                     AcpProtocolInterceptor acpProtocolInterceptor) {
        this.authInterceptor = authInterceptor;
        this.customerInterceptor = customerInterceptor;
        this.acpProtocolInterceptor = acpProtocolInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/seller/**")
                .excludePathPatterns("/api/seller/login");
        registry.addInterceptor(customerInterceptor)
                .addPathPatterns("/api/customer/**")
                .excludePathPatterns("/api/customer/login", "/api/customer/register",
                        "/api/customer/send-code", "/api/customer/login-by-phone");
        // ACP 智能体接入接口：统一校验 Bearer 鉴权与 API-Version
        registry.addInterceptor(acpProtocolInterceptor)
                .addPathPatterns("/api/agent/**", "/carts", "/carts/**", "/checkout_sessions", "/checkout_sessions/**");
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
