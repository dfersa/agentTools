package org.ouri.hermestools.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jackson 全局时间戳偏移配置.
 * <p>
 * Boot 4 默认把 OffsetDateTime 归一到 UTC(Z)输出;DAG 契约(§0)要求
 * 时间戳 ISO 8601 带时区且按 +08:00 原样往返,故关闭 ADJUST 归一。
 * Instant 无偏移概念,不受影响;LocalDateTime 不含时区,同样不受影响。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Configuration
public class JacksonTimezoneConfig {

    /**
     * 时间戳锚定东八区:Boot standard 定制默认 defaultTimeZone(UTC) 把
     * OffsetDateTime 归一为 Z 输出;DAG 契约(§0)要求 +08:00,此处覆盖为东八区。
     * Instant 无偏移概念不受影响;LocalDateTime 不含时区不受影响。
     *
     * @return 定制器
     */
    @Bean
    public JsonMapperBuilderCustomizer cstTimeZoneCustomizer() {
        return builder -> builder.defaultTimeZone(
                java.util.TimeZone.getTimeZone("Asia/Shanghai"));
    }
}
