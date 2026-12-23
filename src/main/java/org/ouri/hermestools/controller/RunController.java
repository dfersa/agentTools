package org.ouri.hermestools.controller;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.common.result.Result;
import org.ouri.hermestools.model.domain.RunRecord;
import org.ouri.hermestools.model.dto.RunCreateRequest;
import org.ouri.hermestools.model.dto.RunStatusPatchRequest;
import org.ouri.hermestools.model.enums.RunStatus;
import org.ouri.hermestools.model.vo.LogSlice;
import org.ouri.hermestools.service.DispatchService;

/**
 * 运行记录 REST 接口.
 * <p>
 * run 是一等资源:POST /api/runs 由工单创建一次运行(异步,202 Accepted),
 * PATCH /api/runs/{id} 做状态变更(仅取消),GET 查询状态与产物。
 * GET /api/runs/{id} 是 Hermes 的 await 轮询面:status 翻终态后 resultSummary 即整理好的结果。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@RestController
@RequestMapping("/api/runs")
public class RunController {

    /** 日志默认最大返回行数 */
    private static final int DEFAULT_MAX_LINES = 500;

    /** 状态变更允许的唯一目标:取消 */
    private static final String PATCH_STATUS_CANCELLED = "cancelled";

    private final DispatchService dispatchService;

    /**
     * 构造器.
     *
     * @param dispatchService 派单服务
     */
    public RunController(DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    /**
     * 创建运行(派单)。异步执行:立即返回 202 Accepted,Location 指向运行资源.
     *
     * @param request 创建请求(工单主键)
     * @return 运行记录(status=running)
     */
    @PostMapping
    public ResponseEntity<Result<RunRecord>> create(@Valid @RequestBody RunCreateRequest request) {
        RunRecord record = dispatchService.dispatch(request.ticketId());
        URI location = URI.create("/api/runs/" + record.getId());
        return ResponseEntity.accepted().location(location).body(Result.ok(record));
    }

    /**
     * 运行记录列表.
     *
     * @param ticketId 工单过滤(可选)
     * @param status   状态过滤(可选:running/done/failed/cancelled)
     * @return 运行记录列表
     */
    @GetMapping
    public Result<List<RunRecord>> list(@RequestParam(value = "ticketId", required = false) String ticketId,
                                        @RequestParam(value = "status", required = false) String status) {
        return Result.ok(dispatchService.listRuns(ticketId, parseStatus(status)));
    }

    /**
     * 运行详情(Hermes 轮询面).
     *
     * @param id 运行记录主键
     * @return 运行记录
     */
    @GetMapping("/{id}")
    public Result<RunRecord> get(@PathVariable("id") String id) {
        return Result.ok(dispatchService.getRun(id));
    }

    /**
     * 状态变更(仅支持取消:status=cancelled).
     *
     * @param id      运行记录主键
     * @param request 状态变更请求
     * @return 变更后的运行记录
     */
    @PatchMapping("/{id}")
    public Result<RunRecord> patchStatus(@PathVariable("id") String id,
                                         @Valid @RequestBody RunStatusPatchRequest request) {
        if (!PATCH_STATUS_CANCELLED.equalsIgnoreCase(request.status())) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "仅支持 status=cancelled, 收到: " + request.status());
        }
        return Result.ok(dispatchService.stop(id));
    }

    /**
     * 控制台日志片段(断点续读).
     *
     * @param id       运行记录主键
     * @param fromLine 起始行号(默认 0)
     * @param maxLines 最大行数(默认 500)
     * @return 日志片段
     */
    @GetMapping("/{id}/log")
    public Result<LogSlice> log(@PathVariable("id") String id,
                                @RequestParam(value = "fromLine", defaultValue = "0") long fromLine,
                                @RequestParam(value = "maxLines", defaultValue = "500") int maxLines) {
        return Result.ok(dispatchService.readLog(id, fromLine, capMaxLines(maxLines)));
    }

    /**
     * 子 bot 报告(reply.md 全文).
     *
     * @param id 运行记录主键
     * @return 报告全文
     */
    @GetMapping("/{id}/reply")
    public Result<String> reply(@PathVariable("id") String id) {
        return Result.ok(dispatchService.readReply(id));
    }

    /**
     * 解析状态查询参数(大小写不敏感);空值返回 null,非法值抛参数错误.
     *
     * @param status 原始参数
     * @return 状态枚举或 null
     */
    private RunStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return RunStatus.fromValue(status);
        } catch (IllegalArgumentException e) {
            throw new BizException(ErrorCode.PARAM_INVALID, "非法运行状态: " + status);
        }
    }

    /**
     * 行数上限护栏.
     *
     * @param maxLines 请求行数
     * @return 限幅后的行数
     */
    private int capMaxLines(int maxLines) {
        return Math.min(Math.max(1, maxLines), DEFAULT_MAX_LINES);
    }
}
