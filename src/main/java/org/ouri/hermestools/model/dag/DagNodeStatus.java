package org.ouri.hermestools.model.dag;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * DAG 节点状态(契约 §0 六态).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public enum DagNodeStatus {

    /** 待派发 */
    PENDING,
    /** 执行中 */
    RUNNING,
    /** 通过 */
    PASSED,
    /** 待裁定 */
    ARBITRATION,
    /** 失败 */
    FAILED,
    /** 已打断 */
    INTERRUPTED;

    /**
     * JSON 序列化值:小写字符串.
     *
     * @return 小写枚举名
     */
    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    /**
     * 反序列化(大小写不敏感).
     *
     * @param value 状态值
     * @return 对应枚举
     * @throws IllegalArgumentException 非法值
     */
    @JsonCreator
    public static DagNodeStatus fromValue(String value) {
        return valueOf(value.toUpperCase());
    }
}
