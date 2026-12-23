package org.ouri.hermestools.model.dag;

import lombok.Getter;
import lombok.Setter;

/**
 * DAG 统计(契约 §1,由 Java 每次写盘时重算,看板不自行统计).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class DagStats {

    /** 节点总数 */
    private int total;

    /** 通过数 */
    private int passed;

    /** 执行中数 */
    private int running;

    /** 待派发数 */
    private int pending;

    /** 待裁定数 */
    private int arbitration;

    /** 失败数 */
    private int failed;
}
