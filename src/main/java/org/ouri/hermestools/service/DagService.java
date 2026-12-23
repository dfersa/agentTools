package org.ouri.hermestools.service;

import org.ouri.hermestools.model.dag.DagState;
import org.ouri.hermestools.model.dto.DagCommandRequest;
import org.ouri.hermestools.model.vo.DagCommandResponse;

/**
 * DAG 引擎服务(契约 dag-contract.md v1:Java=唯一写入方+业务逻辑).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public interface DagService {

    /**
     * 全量读取(契约 §4):返回完整 DAG 状态,stats 重算填充.
     *
     * @return DAG 全量状态
     */
    DagState getDag();

    /**
     * 执行看板命令(契约 §3,业务逻辑在 Java):
     * 校验状态机 → 改内存 → 重算 stats → 原子写盘 → SSE 广播.
     *
     * @param request 命令请求
     * @return {ok,node,status} 或 {ok:false,error}(非法命令不改状态)
     */
    DagCommandResponse executeCommand(DagCommandRequest request);

    /**
     * 广播 stdout 过程行(契约 §2 node.comment,kind=note;下一步接派单 tail).
     *
     * @param nodeId 节点 id
     * @param line   stdout 一行
     */
    void publishNodeOutput(String nodeId, String line);
}
