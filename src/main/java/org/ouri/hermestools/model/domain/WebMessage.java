package org.ouri.hermestools.model.domain;

import java.time.Instant;

import lombok.Getter;
import lombok.Setter;

import org.ouri.hermestools.model.enums.WebMessageStatus;

/**
 * 网页大模型消息(一次发送-回复往返).
 * <p>
 * 落盘到 data/web-messages.json;状态翻终态后 reply 即整理好的回复文本。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class WebMessage {

    /** 主键(UUID) */
    private String id;

    /** 渠道 id(如 deepseek) */
    private String channelId;

    /** 发送的消息内容 */
    private String content;

    /** 状态 */
    private WebMessageStatus status;

    /** 回复文本(未完成时为 null) */
    private String reply;

    /** 失败原因(成功时为 null) */
    private String error;

    /** 关联对话计时记录 id */
    private String conversationId;

    /** 创建时间 */
    private Instant createdAt;

    /** 完成时间(未完成时为 null) */
    private Instant finishedAt;

    /** 往返时长(毫秒,未完成时为 null) */
    private Long durationMs;
}
