package org.ouri.hermestools.model.dag;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * DAG 节点类型(契约 §0:类型后缀枚举).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public enum DagNodeType {

    /** 开发 */
    DEV,
    /** 测试 */
    TEST,
    /** 通用 */
    GENERAL,
    /** 评审 */
    REVIEW;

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
     * @param value 类型值
     * @return 对应枚举
     * @throws IllegalArgumentException 非法值
     */
    @JsonCreator
    public static DagNodeType fromValue(String value) {
        return valueOf(value.toUpperCase());
    }
}
