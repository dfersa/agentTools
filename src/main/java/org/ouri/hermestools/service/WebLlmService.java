package org.ouri.hermestools.service;

import java.util.List;

import org.ouri.hermestools.model.domain.WebMessage;
import org.ouri.hermestools.model.dto.WebMessageSendRequest;
import org.ouri.hermestools.model.vo.ChannelInfo;

/**
 * 网页端大模型服务.
 * <p>
 * 异步消息:sendMessage 立即返回(WebMessage.status=running,Hermes 随后轮询
 * getMessage),同渠道串行、跨渠道并行。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public interface WebLlmService {

    /**
     * 渠道清单(含实现状态、启用状态、忙碌状态).
     *
     * @return 渠道信息列表
     */
    List<ChannelInfo> listChannels();

    /**
     * 发送消息(异步):网页端发出并监视回复,立即返回消息记录.
     *
     * @param channelId 渠道 id
     * @param request   发送请求
     * @return 消息记录(status=running)
     */
    WebMessage sendMessage(String channelId, WebMessageSendRequest request);

    /**
     * 查询消息(Hermes await 轮询面).
     *
     * @param messageId 消息主键
     * @return 消息记录
     */
    WebMessage getMessage(String messageId);

    /**
     * 打开会话:启动可见浏览器供人工登录.
     *
     * @param channelId 渠道 id
     */
    void openSession(String channelId);

    /**
     * 关闭会话(释放浏览器上下文).
     *
     * @param channelId 渠道 id
     */
    void closeSession(String channelId);
}
