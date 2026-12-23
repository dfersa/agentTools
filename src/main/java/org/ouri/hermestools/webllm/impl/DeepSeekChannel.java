package org.ouri.hermestools.webllm.impl;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.TimeoutError;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.webllm.BrowserSession;
import org.ouri.hermestools.webllm.Channel;
import org.ouri.hermestools.webllm.ChannelReply;
import org.ouri.hermestools.webllm.PlaywrightManager;

/**
 * DeepSeek 网页渠道(chat.deepseek.com).
 * <p>
 * 发送:填输入框 + 回车(比按钮选择器稳定);接收:轮询最后一个回复块,
 * 连续多次文本不变视为生成完成。选择器集中为常量,页面改版按此调整。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Component
public class DeepSeekChannel implements Channel {

    private static final Logger LOGGER = LoggerFactory.getLogger(DeepSeekChannel.class);

    /** 渠道 id */
    public static final String CHANNEL_ID = "deepseek";

    /** 渠道显示名 */
    private static final String DISPLAY_NAME = "DeepSeek";

    /** 网页地址 */
    private static final String BASE_URL = "https://chat.deepseek.com";

    /** 输入框选择器(textarea 或 contenteditable 均适用 fill) */
    private static final String INPUT_SELECTOR = "#chat-input";

    /** 助手回复块选择器 */
    private static final String REPLY_SELECTOR = "div.ds-markdown--block";

    /** 输入框出现等待时长(毫秒):超时视为未登录 */
    private static final long INPUT_WAIT_MS = 10_000;

    /** 回复轮询间隔(毫秒) */
    private static final long POLL_INTERVAL_MS = 800;

    /** 文本连续不变的轮询次数阈值(视为生成完成) */
    private static final int STABLE_POLLS_REQUIRED = 3;

    /** 回复文本最大长度(超出截断,防膨胀) */
    private static final int REPLY_MAX_LENGTH = 50_000;

    private final PlaywrightManager playwrightManager;
    private final AppProperties properties;
    private BrowserSession session;

    /**
     * 构造器.
     *
     * @param playwrightManager Playwright 管理器
     * @param properties        应用配置
     */
    public DeepSeekChannel(PlaywrightManager playwrightManager, AppProperties properties) {
        this.playwrightManager = playwrightManager;
        this.properties = properties;
    }

    /** {@inheritDoc} */
    @Override
    public String id() {
        return CHANNEL_ID;
    }

    /** {@inheritDoc} */
    @Override
    public String displayName() {
        return DISPLAY_NAME;
    }

    /** {@inheritDoc} */
    @Override
    public boolean implemented() {
        return true;
    }

    /** {@inheritDoc} */
    @Override
    public ChannelReply ask(String content) {
        long start = System.currentTimeMillis();
        BrowserSession current = ensureSession();
        try {
            Page page = current.page();
            page.navigate(BASE_URL);
            waitInputReady(page);
            int before = page.locator(REPLY_SELECTOR).count();
            Locator input = page.locator(INPUT_SELECTOR);
            input.fill(content);
            input.press("Enter");
            LOGGER.info("消息已发送到 DeepSeek 网页");
            String text = waitForReply(page, before);
            return new ChannelReply(text, System.currentTimeMillis() - start);
        } catch (BizException e) {
            throw e;
        } catch (TimeoutError e) {
            throw new BizException(ErrorCode.LOGIN_REQUIRED,
                    "DeepSeek 页面未就绪(大概率未登录), 请先 POST /api/webllm/channels/"
                            + CHANNEL_ID + "/session 打开浏览器人工登录");
        } catch (PlaywrightException e) {
            throw new BizException(ErrorCode.SEND_FAILED, "DeepSeek 页面操作失败: " + e.getMessage());
        }
    }

    /** {@inheritDoc} */
    @Override
    public void openSession() {
        synchronized (this) {
            closeSessionQuietly();
            session = playwrightManager.openSession(CHANNEL_ID, false);
            session.page().navigate(BASE_URL);
        }
    }

    /** {@inheritDoc} */
    @Override
    public void closeSession() {
        synchronized (this) {
            closeSessionQuietly();
        }
    }

    /**
     * 确保会话可用(懒创建;页面已关闭时重建).
     *
     * @return 可用会话
     */
    private BrowserSession ensureSession() {
        synchronized (this) {
            if (session == null || session.page().isClosed()) {
                boolean headless = properties.getWebLlm().channelProps(CHANNEL_ID).isHeadless();
                session = playwrightManager.openSession(CHANNEL_ID, headless);
            }
            return session;
        }
    }

    /**
     * 等待输入框出现(未登录时会跳登录态,超时即 LOGIN_REQUIRED).
     *
     * @param page 页面
     */
    private void waitInputReady(Page page) {
        page.waitForSelector(INPUT_SELECTOR, new Page.WaitForSelectorOptions()
                .setTimeout(INPUT_WAIT_MS));
    }

    /**
     * 轮询等待回复生成完成(最后一个回复块文本连续多次不变).
     *
     * @param page          页面
     * @param beforeReplies 发送前的回复块数量
     * @return 回复文本
     */
    private String waitForReply(Page page, int beforeReplies) {
        long askTimeoutSeconds = properties.getWebLlm().getAskTimeoutSeconds();
        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(askTimeoutSeconds);
        String last = null;
        int stable = 0;
        while (System.currentTimeMillis() < deadline) {
            page.waitForTimeout(POLL_INTERVAL_MS);
            Locator replies = page.locator(REPLY_SELECTOR);
            int count = replies.count();
            if (count <= beforeReplies) {
                stable = 0;
                continue;
            }
            String text = readReplyText(replies, count - 1);
            if (Objects.equals(text, last) && !Objects.isNull(text) && !text.isBlank()) {
                stable++;
                if (stable >= STABLE_POLLS_REQUIRED) {
                    return text;
                }
            } else {
                stable = 0;
                last = text;
            }
        }
        throw new BizException(ErrorCode.SEND_FAILED,
                "等待 DeepSeek 回复超时(" + askTimeoutSeconds + " 秒)");
    }

    /**
     * 读取指定回复块文本(DOM 流式重排时可能瞬时失败,按空串处理等待下一轮).
     *
     * @param replies 回复块定位器
     * @param index   块序号
     * @return 文本
     */
    private String readReplyText(Locator replies, int index) {
        try {
            return replies.nth(index).innerText();
        } catch (PlaywrightException e) {
            return "";
        }
    }

    /**
     * 截断回复文本.
     *
     * @param text 原文本
     * @return 截断后文本
     */
    private String truncate(String text) {
        if (text == null || text.length() <= REPLY_MAX_LENGTH) {
            return text;
        }
        return text.substring(0, REPLY_MAX_LENGTH) + "...(已截断)";
    }

    /**
     * 静默关闭会话.
     */
    private void closeSessionQuietly() {
        if (session != null) {
            session.close();
            session = null;
            LOGGER.info("DeepSeek 浏览器会话已关闭");
        }
    }
}
