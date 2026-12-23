package org.ouri.hermestools.model.domain;

import java.time.Instant;

import lombok.Getter;
import lombok.Setter;

import org.ouri.hermestools.model.enums.ConversationStatus;
import org.ouri.hermestools.model.enums.ConversationType;

/**
 * 对话计时记录.
 * <p>
 * 每次经 HermesTools 调度的对话(子 bot 派单、网页大模型消息往返)
 * 由 Java 侧自动开始/结束计时,落盘到 data/conversations.json。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class Conversation {

    /** 主键(UUID) */
    private String id;

    /** 对话类型 */
    private ConversationType type;

    /** 通道:子 bot 名或网页渠道 id(如 deepseek) */
    private String channel;

    /** 主题摘要(工单标题或消息内容截断) */
    private String subject;

    /** 状态 */
    private ConversationStatus status;

    /** 开始时间 */
    private Instant startedAt;

    /** 结束时间(未结束时为 null) */
    private Instant finishedAt;

    /** 时长(毫秒,未结束时为 null) */
    private Long durationMs;

    /** 关联业务主键:RunRecord id 或 WebMessage id */
    private String refId;
}
