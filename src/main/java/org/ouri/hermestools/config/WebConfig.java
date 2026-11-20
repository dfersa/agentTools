package org.ouri.hermestools.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 配置:开发期跨域.
 * <p>
 * 前后端分离开发模式下,前端 dev server(5173)跨域调用后端(8700)。
 * 生产部署同源(或网关代理)后可移除。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** 前端 dev server 地址(Vite 默认端口) */
    private static final String FRONTEND_ORIGIN = "http://localhost:5173";

    /** CORS 预检缓存时长(秒) */
    private static final long MAX_AGE_SECONDS = 3600L;

    /** {@inheritDoc} */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(FRONTEND_ORIGIN)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(MAX_AGE_SECONDS);
    }
}
