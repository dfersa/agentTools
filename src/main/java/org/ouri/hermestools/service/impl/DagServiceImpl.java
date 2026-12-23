package org.ouri.hermestools.service.impl;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import org.ouri.hermestools.model.dag.DagComment;
import org.ouri.hermestools.model.dag.DagCommentKind;
import org.ouri.hermestools.model.dag.DagNode;
import org.ouri.hermestools.model.dag.DagNodeStatus;
import org.ouri.hermestools.model.dag.DagStats;
import org.ouri.hermestools.model.dag.DagState;
import org.ouri.hermestools.model.dag.DagTaskState;
import org.ouri.hermestools.model.dto.DagCommandRequest;
import org.ouri.hermestools.model.vo.DagCommandResponse;
import org.ouri.hermestools.service.DagEventPublisher;
import org.ouri.hermestools.service.DagService;
import org.ouri.hermestools.store.DagFileStore;

/**
 * DAG 引擎服务实现(契约 dag-contract.md v1).
 * <p>
 * 命令语义与看板 Python 端保持一致(两端对同一契约):
 * interrupt 仅 running|pending;arbitrate 仅 arbitration;redispatch 仅 failed|interrupted;
 * pause/resume 任务级。所有变更:改内存 → 重算 stats → 原子写盘 → SSE 广播。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Service
public class DagServiceImpl implements DagService {

    private static final Logger LOGGER = LoggerFactory.getLogger(DagServiceImpl.class);

    /** 固定东八区(契约 §0 时间戳约定) */
    private static final ZoneOffset CST = ZoneOffset.ofHours(8);

    /** 命令名 */
    private static final String CMD_INTERRUPT = "interrupt";
    private static final String CMD_ARBITRATE = "arbitrate";
    private static final String CMD_REDISPATCH = "redispatch";
    private static final String CMD_ADD_COMMENT = "addComment";
    private static final String CMD_PAUSE = "pause";
    private static final String CMD_RESUME = "resume";

    /** 系统署名(Java 引擎自身产生) */
    private static final String BY_SYSTEM = "system";

    private final DagFileStore dagFileStore;
    private final DagEventPublisher eventPublisher;

    /**
     * 构造器.
     *
     * @param dagFileStore   DAG 文件存储
     * @param eventPublisher SSE 广播器
     */
    public DagServiceImpl(DagFileStore dagFileStore, DagEventPublisher eventPublisher) {
        this.dagFileStore = dagFileStore;
        this.eventPublisher = eventPublisher;
    }

    /** {@inheritDoc} */
    @Override
    public DagState getDag() {
        DagState state = dagFileStore.load();
        state.setStats(computeStats(state));
        return state;
    }

    /** {@inheritDoc} */
    @Override
    public DagCommandResponse executeCommand(DagCommandRequest request) {
        String cmd = request.cmd();
        try {
            DagState state = dagFileStore.load();
            switch (cmd) {
                case CMD_PAUSE, CMD_RESUME -> {
                    return executeTaskCommand(state, cmd);
                }
                case CMD_INTERRUPT, CMD_ARBITRATE, CMD_REDISPATCH, CMD_ADD_COMMENT -> {
                    return executeNodeCommand(state, request);
                }
                default -> {
                    return DagCommandResponse.failure("未知命令: " + cmd);
                }
            }
        } catch (BizResponseException e) {
            return DagCommandResponse.failure(e.getMessage());
        }
    }

    /** {@inheritDoc} */
    @Override
    public void publishNodeOutput(String nodeId, String line) {
        DagState state = dagFileStore.load();
        DagNode node = requireNode(state, nodeId);
        DagComment comment = new DagComment(node.getOwner() == null ? BY_SYSTEM : node.getOwner(),
                DagCommentKind.NOTE, line, nowText());
        node.getComments().add(comment);
        dagFileStore.save(state);
        eventPublisher.publish("node.comment", java.util.Map.of(
                "node", nodeId,
                "comment", comment));
    }

    /**
     * 任务级命令(pause/resume).
     *
     * @param state 全量状态
     * @param cmd   命令名
     * @return 响应
     */
    private DagCommandResponse executeTaskCommand(DagState state, String cmd) {
        boolean resume = CMD_RESUME.equals(cmd);
        state.setState(resume ? DagTaskState.RUNNING : DagTaskState.PAUSED);
        persistAndBroadcastState(state);
        eventPublisher.publish("task.state", java.util.Map.of("state",
                resume ? DagTaskState.RUNNING.toValue() : DagTaskState.PAUSED.toValue()));
        LOGGER.info("DAG 任务级命令执行: cmd={}, state={}", cmd, state.getState());
        return DagCommandResponse.success(null, state.getState().toValue());
    }

    /**
     * 节点级命令(interrupt/arbitrate/redispatch/addComment).
     *
     * @param state   全量状态
     * @param request 命令请求
     * @return 响应
     */
    private DagCommandResponse executeNodeCommand(DagState state, DagCommandRequest request) {
        String cmd = request.cmd();
        String nodeId = request.node();
        if (nodeId == null || nodeId.isBlank()) {
            throw new BizResponseException("该命令需要 node 参数");
        }
        DagNode node = requireNode(state, nodeId);
        switch (cmd) {
            case CMD_INTERRUPT -> doInterrupt(node, request);
            case CMD_ARBITRATE -> doArbitrate(node, request);
            case CMD_REDISPATCH -> doRedispatch(node, request);
            case CMD_ADD_COMMENT -> doAddComment(node, request);
            default -> throw new BizResponseException("未知命令: " + cmd);
        }
        persistAndBroadcastState(state);
        LOGGER.info("DAG 节点命令执行: cmd={}, node={}, status={}", cmd, nodeId, node.getStatus());
        return DagCommandResponse.success(nodeId, node.getStatus().toValue());
    }

    /**
     * 打断:仅 running|pending 合法 → interrupted + ruling 消息.
     *
     * @param node    目标节点
     * @param request 命令请求
     */
    private void doInterrupt(DagNode node, DagCommandRequest request) {
        if (node.getStatus() != DagNodeStatus.RUNNING && node.getStatus() != DagNodeStatus.PENDING) {
            throw new BizResponseException(
                    node.getId() + " 状态 " + node.getStatus().toValue() + " 不可打断");
        }
        node.setStatus(DagNodeStatus.INTERRUPTED);
        node.setProc(null);
        node.getComments().add(new DagComment("main", DagCommentKind.RULING,
                "打断: " + orDefault(request.note(), "手动"), nowText()));
        eventPublisher.publish("node.state", java.util.Map.of(
                "node", node.getId(), "status", DagNodeStatus.INTERRUPTED.toValue(),
                "ts", nowText()));
    }

    /**
     * 裁定:仅 arbitration 合法 → owner 落定 + running + attempts+1 + ruling 消息.
     *
     * @param node    目标节点
     * @param request 命令请求
     */
    private void doArbitrate(DagNode node, DagCommandRequest request) {
        if (node.getStatus() != DagNodeStatus.ARBITRATION) {
            throw new BizResponseException(
                    node.getId() + " 状态 " + node.getStatus().toValue() + " 不可裁定（需 arbitration）");
        }
        node.setOwner(orDefault(request.owner(), "code"));
        node.setStatus(DagNodeStatus.RUNNING);
        node.setAttempts(node.getAttempts() + 1);
        node.setStarted(OffsetDateTime.now(CST));
        String ruling = "裁定 → " + node.getOwner() + orSuffix(request.note(), " ({})");
        node.getComments().add(new DagComment("main", DagCommentKind.RULING, ruling, nowText()));
        eventPublisher.publish("node.update", java.util.Map.of(
                "node", node.getId(),
                "fields", java.util.Map.of("owner", node.getOwner(), "attempts", node.getAttempts())));
        eventPublisher.publish("node.state", java.util.Map.of(
                "node", node.getId(), "status", DagNodeStatus.RUNNING.toValue(), "ts", nowText()));
    }

    /**
     * 重派:仅 failed|interrupted 合法 → pending + attempts+1 + result 清空 + order 消息.
     *
     * @param node    目标节点
     * @param request 命令请求
     */
    private void doRedispatch(DagNode node, DagCommandRequest request) {
        if (node.getStatus() != DagNodeStatus.FAILED && node.getStatus() != DagNodeStatus.INTERRUPTED) {
            throw new BizResponseException(
                    node.getId() + " 状态 " + node.getStatus().toValue() + " 不可重派");
        }
        node.setStatus(DagNodeStatus.PENDING);
        node.setAttempts(node.getAttempts() + 1);
        node.setResult(null);
        node.getComments().add(new DagComment("main", DagCommentKind.ORDER,
                "修正目标重派: " + orDefault(request.newGoal(), "重试"), nowText()));
        eventPublisher.publish("node.state", java.util.Map.of(
                "node", node.getId(), "status", DagNodeStatus.PENDING.toValue(), "ts", nowText()));
        eventPublisher.publish("node.update", java.util.Map.of(
                "node", node.getId(), "fields", java.util.Map.of("result", "")));
    }

    /**
     * 留言:追加 note 消息.
     *
     * @param node    目标节点
     * @param request 命令请求
     */
    private void doAddComment(DagNode node, DagCommandRequest request) {
        DagComment comment = new DagComment(orDefault(request.by(), "main"),
                DagCommentKind.NOTE, orDefault(request.text(), "(空)"), nowText());
        node.getComments().add(comment);
        eventPublisher.publish("node.comment", java.util.Map.of(
                "node", node.getId(), "comment", comment));
    }

    /**
     * 写盘 + 更新时间戳 + 重算 stats(变更类命令的统一收尾).
     *
     * @param state 全量状态
     */
    private void persistAndBroadcastState(DagState state) {
        state.setUpdated(OffsetDateTime.now(CST));
        state.setStats(computeStats(state));
        dagFileStore.save(state);
    }

    /**
     * 重算 stats(契约:每次写盘时由 Java 重算).
     *
     * @param state 全量状态
     * @return 统计
     */
    private DagStats computeStats(DagState state) {
        DagStats stats = new DagStats();
        List<DagNode> nodes = state.getNodes() == null ? List.of() : state.getNodes();
        stats.setTotal(nodes.size());
        for (DagNode node : nodes) {
            switch (node.getStatus()) {
                case PENDING -> stats.setPending(stats.getPending() + 1);
                case RUNNING -> stats.setRunning(stats.getRunning() + 1);
                case PASSED -> stats.setPassed(stats.getPassed() + 1);
                case ARBITRATION -> stats.setArbitration(stats.getArbitration() + 1);
                case FAILED -> stats.setFailed(stats.getFailed() + 1);
                case INTERRUPTED -> {
                    // 契约 stats 六项不含 interrupted,不计数
                }
                default -> throw new IllegalStateException("未知节点状态: " + node.getStatus());
            }
        }
        return stats;
    }

    /**
     * 按节点 id 取节点.
     *
     * @param state  全量状态
     * @param nodeId 节点 id
     * @return 节点
     */
    private DagNode requireNode(DagState state, String nodeId) {
        return state.getNodes().stream()
                .filter(n -> n.getId().equals(nodeId))
                .findFirst()
                .orElseThrow(() -> new BizResponseException("节点 " + nodeId + " 不存在"));
    }

    /**
     * 当前时间文本(东八区 ISO 带时区).
     *
     * @return 时间戳文本
     */
    private String nowText() {
        return OffsetDateTime.now(CST).toString();
    }

    /**
     * 空值兜底.
     *
     * @param value        原值
     * @param defaultValue 兜底值
     * @return 非空值
     */
    private String orDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }

    /**
     * 非空时按模板拼接("{}" 为占位).
     *
     * @param value      原值
     * @param template   模板
     * @return 拼接结果(原值为空返回空串)
     */
    private String orSuffix(String value, String template) {
        return value == null || value.isBlank() ? "" : template.replace("{}", value);
    }

    /**
     * 命令业务失败(转 {ok:false,error} 响应,不改状态).
     */
    private static final class BizResponseException extends RuntimeException {

        private BizResponseException(String message) {
            super(message);
        }
    }
}
