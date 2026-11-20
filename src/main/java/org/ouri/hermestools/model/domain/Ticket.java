package org.ouri.hermestools.model.domain;

import java.time.Instant;

import lombok.Getter;
import lombok.Setter;

import org.ouri.hermestools.model.enums.TicketStatus;

/**
 * 工单实体.
 * <p>
 * 工单 = 自包含任务书:正文必须自带环境、红线、步骤与验收标准,
 * 派给子 bot 的隔离会话后可独立执行,不依赖任何外部上下文。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@Getter
@Setter
public class Ticket {

    /** 主键(UUID) */
    private String id;

    /** 目标 bot(须在 hermes.tools.bots 白名单内) */
    private String bot;

    /** 标题 */
    private String title;

    /** 正文(自包含任务书) */
    private String content;

    /** 状态 */
    private TicketStatus status;

    /** 创建时间 */
    private Instant createdAt;

    /** 最近更新时间 */
    private Instant updatedAt;
}
