package org.ouri.hermestools.model.dag;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * DAG 信箱消息类型(契约 §1.1).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public enum DagCommentKind {

    /** 主会话下发的工单 */
    ORDER,
    /** 子 bot 最终结果(与 node.result 同源) */
    RESULT,
    /** 主会话裁定结论 */
    RULING,
    /** 过程留痕(stdout 流式行、系统提示) */
    NOTE,
    /** 报错/打断原因 */
    ERROR;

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
    public static DagCommentKind fromValue(String value) {
        return valueOf(value.toUpperCase());
    }
}
