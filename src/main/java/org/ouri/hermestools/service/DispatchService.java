package org.ouri.hermestools.service;

import java.util.List;

import org.ouri.hermestools.model.domain.RunRecord;
import org.ouri.hermestools.model.enums.RunStatus;
import org.ouri.hermestools.model.vo.LogSlice;

/**
 * 派单服务.
 * <p>
 * 异步派单:dispatch 立即返回 RunRecord(Hermes 随后轮询 getRun),
 * 进程退出后自动整理结果(resultSummary)并联动工单状态与对话计时。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public interface DispatchService {

    /**
     * 派单:起子进程运行工单任务,立即返回运行记录.
     *
     * @param ticketId 工单主键
     * @return 运行记录(status=running)
     * @throws org.ouri.hermestools.common.exception.BizException
     *         工单不存在/已有运行中 run/bot 已有运行中任务/进程拉起失败
     */
    RunRecord dispatch(String ticketId);

    /**
     * 停止运行中的 run(强杀进程树).
     *
     * @param runId 运行记录主键
     * @return 停止后的运行记录
     */
    RunRecord stop(String runId);

    /**
     * 查询运行记录(Hermes await 轮询面).
     *
     * @param runId 运行记录主键
     * @return 运行记录
     */
    RunRecord getRun(String runId);

    /**
     * 运行记录列表.
     *
     * @param ticketId 工单过滤(可为 null)
     * @param status   状态过滤(可为 null)
     * @return 运行记录列表
     */
    List<RunRecord> listRuns(String ticketId, RunStatus status);

    /**
     * 读取控制台日志片段(支持断点续读).
     *
     * @param runId    运行记录主键
     * @param fromLine 起始行号(0 起)
     * @param maxLines 最大行数
     * @return 日志片段
     */
    LogSlice readLog(String runId, long fromLine, int maxLines);

    /**
     * 读取子 bot 报告(reply.md).
     *
     * @param runId 运行记录主键
     * @return 报告全文
     */
    String readReply(String runId);
}
