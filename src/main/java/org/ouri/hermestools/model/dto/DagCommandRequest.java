package org.ouri.hermestools.model.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * DAG 命令请求(契约 §3).
 * <p>
 * 六命令:interrupt/arbitrate/redispatch/addComment/pause/resume;
 * 除 pause/resume 外均需 node。
 *
 * @param cmd     命令名
 * @param node    目标节点 id(pause/resume 可空)
 * @param owner   arbitrate: 裁定的 bot
 * @param note    interrupt/arbitrate: 理由
 * @param newGoal redispatch: 修正后的目标
 * @param text    addComment: 留言内容
 * @param by      addComment: 署名(默认 main)
 * @author HermesTools
 * @date 2026-11-21
 */
public record DagCommandRequest(
        @NotBlank(message = "cmd 不能为空") String cmd,
        String node,
        String owner,
        String note,
        String newGoal,
        String text,
        String by) {
}
