package org.ouri.hermestools.model.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * DAG 命令响应(契约 §3 统一结构,裸 JSON 非 Result 包装).
 *
 * @param ok     是否执行成功
 * @param node   目标节点 id(成功时)
 * @param status 执行后的节点/任务状态(成功时)
 * @param error  失败原因(失败时)
 * @author HermesTools
 * @date 2026-11-21
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DagCommandResponse(boolean ok, String node, String status, String error) {

    /**
     * 成功响应.
     *
     * @param node   节点 id(任务级命令为 null)
     * @param status 执行后状态
     * @return 响应
     */
    public static DagCommandResponse success(String node, String status) {
        return new DagCommandResponse(true, node, status, null);
    }

    /**
     * 失败响应.
     *
     * @param error 原因
     * @return 响应
     */
    public static DagCommandResponse failure(String error) {
        return new DagCommandResponse(false, null, null, error);
    }
}
