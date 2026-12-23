package org.ouri.hermestools.webllm;

import java.nio.file.Path;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;

/**
 * 浏览器会话(渠道级持久化上下文).
 *
 * @param context 浏览器上下文(带独立用户数据目录,登录态持久)
 * @param page    会话主页面
 * @author HermesTools
 * @date 2026-11-21
 */
public record BrowserSession(BrowserContext context, Page page) {

    /**
     * 关闭会话(上下文连同页面;重复关闭安全).
     */
    public void close() {
        try {
            context.close();
        } catch (RuntimeException e) {
            // 上下文可能已被外部关闭,忽略
        }
    }

    /**
     * 会话 profile 目录:{browserDir}/{channelId}/profile.
     *
     * @param browserDir 浏览器数据根目录
     * @param channelId  渠道 id
     * @return profile 目录
     */
    public static Path profileDirOf(String browserDir, String channelId) {
        return Path.of(browserDir).toAbsolutePath().normalize().resolve(channelId).resolve("profile");
    }
}
