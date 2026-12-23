package org.ouri.hermestools.model.dag;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * DAG 节点执行结果(契约 §1,仅 passed/failed 后存在).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
@AllArgsConstructor
public class DagResult {

    /** 是否成功(由 stdout 结尾 RESULT: ok|fail 决定) */
    private boolean ok;

    /** 一句话结果 */
    private String summary;

    /** 产物路径列表(空则 []) */
    private List<String> artifacts;
}
