package org.ouri.hermestools.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI(Swagger)文档配置.
 * <p>
 * 调试入口:http://localhost:8700/swagger-ui.html。
 * 接口统一返回 {@link org.ouri.hermestools.common.result.Result} 包装,
 * 文档由 springdoc 按注解映射自动生成,控制器不额外加注解噪音。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Configuration
public class OpenApiConfig {

    /**
     * OpenAPI 基本信息.
     *
     * @return OpenAPI 文档
     */
    @Bean
    public OpenAPI hermesToolsOpenApi() {
        return new OpenAPI().info(new Info()
                .title("HermesTools API")
                .description("Agent 派单与监控平台:工单 / 派单子 bot / 对话计时 / 网页端大模型渠道")
                .version("0.0.1-SNAPSHOT"));
    }
}
