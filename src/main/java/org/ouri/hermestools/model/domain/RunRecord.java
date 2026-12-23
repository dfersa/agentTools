package org.ouri.hermestools.model.domain;

import java.time.Instant;

import lombok.Getter;
import lombok.Setter;

import org.ouri.hermestools.model.enums.RunStatus;

/**
 * 派单运行记录(一次子 bot 会话).
 * <p>
 * 落盘到 data/runs.json;控制台输出在 data/runs/&lt;runId&gt;/console.log,
 * 子 bot 报告按要求写到 data/runs/&lt;runId&gt;/reply.md。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class RunRecord {

    /** 主键(UUID) */
    private String id;

    /** 关联工单主键 */
    private String ticketId;

    /** 目标 bot */
    private String bot;

    /** 状态 */
    private RunStatus status;

    /** 开始时间 */
    private Instant startedAt;

    /** 结束时间(运行中为 null) */
    private Instant finishedAt;

    /** 进程退出码(运行中为 null) */
    private Integer exitCode;

    /** 工作目录(相对 data-dir 或绝对路径) */
    private String workDir;

    /** 控制台日志文件路径 */
    private String logPath;

    /** 报告文件路径(reply.md,可能不存在) */
    private String replyPath;

    /** 整理后的结果(优先取 reply.md 全文,缺失时取日志尾部) */
    private String resultSummary;

    /** 备注(失败原因等) */
    private String note;
}
