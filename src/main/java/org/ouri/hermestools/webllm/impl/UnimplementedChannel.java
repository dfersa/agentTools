package org.ouri.hermestools.webllm.impl;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.webllm.Channel;
import org.ouri.hermestools.webllm.ChannelReply;

/**
 * 占位渠道(证明 Channel SPI 可插拔).
 * <p>
 * 真实现时:复制 DeepSeekChannel 的骨架,替换页面选择器与交互逻辑即可,
 * 服务层与接口层零改动。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public class UnimplementedChannel implements Channel {

    private final String channelId;
    private final String displayName;

    /**
     * 构造器.
     *
     * @param channelId   渠道 id
     * @param displayName 渠道显示名
     */
    public UnimplementedChannel(String channelId, String displayName) {
        this.channelId = channelId;
        this.displayName = displayName;
    }

    /** {@inheritDoc} */
    @Override
    public String id() {
        return channelId;
    }

    /** {@inheritDoc} */
    @Override
    public String displayName() {
        return displayName;
    }

    /** {@inheritDoc} */
    @Override
    public boolean implemented() {
        return false;
    }

    /** {@inheritDoc} */
    @Override
    public ChannelReply ask(String content) {
        throw new BizException(ErrorCode.CHANNEL_NOT_READY, "渠道尚未实现: " + channelId);
    }

    /** {@inheritDoc} */
    @Override
    public void openSession() {
        throw new BizException(ErrorCode.CHANNEL_NOT_READY, "渠道尚未实现: " + channelId);
    }

    /** {@inheritDoc} */
    @Override
    public void closeSession() {
        // 占位渠道无资源可释放
    }
}
