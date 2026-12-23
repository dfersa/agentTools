package org.ouri.hermestools.webllm.impl;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.ouri.hermestools.webllm.Channel;

/**
 * 渠道注册配置.
 * <p>
 * 占位渠道统一在此注册;qwen/doubao 完成真实现后改为各自的 @Component 即可。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Configuration
public class ChannelConfiguration {

    /**
     * 通义千问网页渠道(占位).
     *
     * @return 渠道
     */
    @Bean
    public Channel qwenChannel() {
        return new UnimplementedChannel("qwen", "通义千问");
    }

    /**
     * 豆包网页渠道(占位).
     *
     * @return 渠道
     */
    @Bean
    public Channel doubaoChannel() {
        return new UnimplementedChannel("doubao", "豆包");
    }
}
