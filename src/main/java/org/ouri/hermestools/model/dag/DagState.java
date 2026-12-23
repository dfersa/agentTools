package org.ouri.hermestools.model.dag;

import java.time.OffsetDateTime;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

/**
 * DAG 任务全量状态(契约 §1,dag.json 的 Java 视图).
 * <p>
 * 单一事实源仅 Java 可写,原子落盘;看板只读 + 发命令。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class DagState {

    /** 契约版本 */
    private int version;

    /** 任务名 */
    private String task;

    /** 原始需求全文 */
    private String requirement;

    /** 创建时间 */
    private OffsetDateTime created;

    /** 最近更新时间 */
    private OffsetDateTime updated;

    /** 任务级状态 */
    private DagTaskState state;

    /** 统计(每次写盘重算) */
    private DagStats stats;

    /** 节点列表 */
    private List<DagNode> nodes;
}
