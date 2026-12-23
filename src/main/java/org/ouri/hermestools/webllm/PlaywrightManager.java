package org.ouri.hermestools.webllm;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

import org.ouri.hermestools.config.AppProperties;

/**
 * Playwright 生命周期管理器.
 * <p>
 * 全局单例 Playwright(驱动二进制随 jar 分发),按渠道打开持久化上下文
 * (系统 Chrome channel,免下载内核;profile 目录持久化登录态)。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Component
public class PlaywrightManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(PlaywrightManager.class);

    /** 系统 Chrome 渠道(复用本机安装的 Chrome,无需 Playwright 下载浏览器内核) */
    private static final String CHROME_CHANNEL = "chrome";

    private final AppProperties properties;
    private Playwright playwright;

    /**
     * 构造器.
     *
     * @param properties 应用配置
     */
    public PlaywrightManager(AppProperties properties) {
        this.properties = properties;
    }

    /**
     * 打开渠道浏览器会话(懒创建 Playwright;profile 目录自动创建).
     *
     * @param channelId 渠道 id(决定 profile 目录)
     * @param headless  是否无头(登录场景传 false)
     * @return 浏览器会话
     */
    public synchronized BrowserSession openSession(String channelId, boolean headless) {
        if (playwright == null) {
            playwright = Playwright.create();
            LOGGER.info("Playwright 已初始化(系统 Chrome channel)");
        }
        Path profileDir = BrowserSession.profileDirOf(properties.getWebLlm().getBrowserDir(), channelId);
        try {
            Files.createDirectories(profileDir);
        } catch (IOException e) {
            throw new IllegalStateException("浏览器 profile 目录创建失败: " + profileDir, e);
        }
        BrowserType.LaunchPersistentContextOptions options =
                new BrowserType.LaunchPersistentContextOptions()
                        .setChannel(CHROME_CHANNEL)
                        .setHeadless(headless);
        BrowserContext context = playwright.chromium().launchPersistentContext(profileDir, options);
        Page page = context.pages().isEmpty() ? context.newPage() : context.pages().get(0);
        LOGGER.info("浏览器会话已打开, channel={}, headless={}", channelId, headless);
        return new BrowserSession(context, page);
    }

    /**
     * 释放全局资源.
     */
    @PreDestroy
    public void shutdown() {
        if (playwright != null) {
            try {
                playwright.close();
            } catch (RuntimeException e) {
                LOGGER.warn("Playwright 关闭异常: {}", e.getMessage());
            }
            playwright = null;
            LOGGER.info("Playwright 已释放");
        }
    }
}
