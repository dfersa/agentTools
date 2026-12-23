package org.ouri.hermestools.webllm;

/**
 * 网页端大模型渠道 SPI.
 * <p>
 * 新增渠道 = 实现本接口并注册为 Spring Bean:
 * 真实现(如 DeepSeekChannel)基于 Playwright 操纵网页;未实现的渠道可先注册占位 Bean。
 * 调用方(WebLlmService)保证同一渠道串行调用,实现方无需自行加锁。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public interface Channel {

    /**
     * 渠道 id(与 hermes.tools.webllm.channels.{id} 配置对应).
     *
     * @return 渠道 id
     */
    String id();

    /**
     * 渠道显示名.
     *
     * @return 显示名
     */
    String displayName();

    /**
     * 是否已实现(占位渠道返回 false).
     *
     * @return true 表示可对话
     */
    boolean implemented();

    /**
     * 发送消息并阻塞等待回复完成.
     * <p>
     * 实现方自行遵守 ask-timeout 配置与 Playwright 默认超时;
     * 未登录抛 {@link org.ouri.hermestools.common.exception.BizException}(LOGIN_REQUIRED),
     * 其他失败抛 SEND_FAILED。
     *
     * @param content 消息内容
     * @return 回复
     */
    ChannelReply ask(String content);

    /**
     * 打开会话:启动可见浏览器供人工登录(登录态随 profile 目录持久化).
     */
    void openSession();

    /**
     * 关闭会话(释放浏览器上下文;重复关闭安全).
     */
    void closeSession();
}
