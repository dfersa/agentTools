package org.ouri.hermestools.webllm;

/**
 * 网页渠道回复.
 *
 * @param content    回复文本
 * @param durationMs 从发送到回复完成的时长(毫秒)
 * @author HermesTools
 * @date 2026-11-21
 */
public record ChannelReply(String content, long durationMs) {
}
