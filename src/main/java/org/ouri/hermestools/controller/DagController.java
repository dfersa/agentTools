package org.ouri.hermestools.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.validation.Valid;

import org.ouri.hermestools.model.dag.DagState;
import org.ouri.hermestools.model.dto.DagCommandRequest;
import org.ouri.hermestools.model.vo.DagCommandResponse;
import org.ouri.hermestools.service.DagEventPublisher;
import org.ouri.hermestools.service.DagService;

/**
 * DAG 看板 REST 接口(契约 dag-contract.md v1 §2/§3/§4).
 * <p>
 * <b>本控制器不使用 Result 统一包装</b>:契约要求 GET /dag 响应体即完整 dag.json、
 * 命令响应为 {ok,node,status}/{ok:false,error} 裸结构,Python live 按裸 JSON 解析,
 * 跨系统契约优先于内部约定。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@RestController
@RequestMapping("/api/dag")
public class DagController {

    private final DagService dagService;
    private final DagEventPublisher eventPublisher;

    /**
     * 构造器.
     *
     * @param dagService     DAG 引擎服务
     * @param eventPublisher SSE 广播器
     */
    public DagController(DagService dagService, DagEventPublisher eventPublisher) {
        this.dagService = dagService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 全量读取(契约 §4):响应体 = 完整 dag.json.
     * <p>
     * 看板首屏(live)用,之后靠 SSE 增量。
     *
     * @return 完整 DAG 状态
     */
    @GetMapping
    public ResponseEntity<DagState> getDag() {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(dagService.getDag());
    }

    /**
     * 事件流(契约 §2):SSE,六类事件(node.state/node.comment/node.result/node.update/
     * task.state/task.done),标准 SSE 帧.
     *
     * @return SSE emitter(text/event-stream)
     */
    @GetMapping("/stream")
    public SseEmitter stream() {
        return eventPublisher.subscribe();
    }

    /**
     * 执行看板命令(契约 §3):业务逻辑在 Java,响应 {ok,node,status}/{ok:false,error}.
     *
     * @param request 命令请求
     * @return 契约统一结构
     */
    @PostMapping("/commands")
    public DagCommandResponse executeCommand(@Valid @RequestBody DagCommandRequest request) {
        return dagService.executeCommand(request);
    }
}
