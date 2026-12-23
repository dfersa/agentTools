package org.ouri.hermestools.model.dag;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Getter;
import lombok.Setter;

/**
 * DAG 节点(契约 §1).
 * <p>
 * 边不单列,由 deps 推导;assign_ts 为契约规定的 snake_case JSON 键。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class DagNode {

    /** 节点 id:&lt;阶段字母&gt;&lt;序号&gt;.&lt;类型&gt;,如 A1.dev */
    private String id;

    /** 一句话目标 */
    private String title;

    /** 节点类型 */
    private DagNodeType type;

    /** 状态(六态) */
    private DagNodeStatus status;

    /** 依赖节点 id 列表(deps:["A0.dev"] 即 A0.dev → 本节点) */
    private List<String> deps;

    /** 执行 bot;null=尚未裁定 */
    private String owner;

    /** 派发时间(契约 JSON 键为 assign_ts) */
    @JsonProperty("assign_ts")
    private java.time.OffsetDateTime assignTs;

    /** 开始时间(未开始为 null) */
    private java.time.OffsetDateTime started;

    /** 结束时间(未结束为 null) */
    private java.time.OffsetDateTime finished;

    /** 第几次执行 */
    private int attempts;

    /** 运行进程信息(仅 status=running 时存在,其余 null) */
    private DagProc proc;

    /** 信箱消息列表 */
    private List<DagComment> comments;

    /** 执行结果(仅 passed/failed 后存在,否则 null) */
    private DagResult result;
}
