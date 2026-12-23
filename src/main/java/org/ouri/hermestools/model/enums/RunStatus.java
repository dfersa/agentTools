package org.ouri.hermestools.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 派单运行状态枚举.
 * <p>
 * 状态机:RUNNING -&gt; DONE / FAILED / CANCELLED;
 * exit=0 且报告存在 -&gt; DONE,其余退出 -&gt; FAILED,人工/超时停止 -&gt; CANCELLED / FAILED。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public enum RunStatus {

    /** 运行中 */
    RUNNING,
    /** 完成(exit=0 且报告存在) */
    DONE,
    /** 失败(退出码非 0/报告缺失/超时) */
    FAILED,
    /** 人工停止 */
    CANCELLED;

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
     * 反序列化(JSON 或查询参数,大小写不敏感).
     *
     * @param value 状态值
     * @return 对应枚举
     * @throws IllegalArgumentException 非法值
     */
    @JsonCreator
    public static RunStatus fromValue(String value) {
        return valueOf(value.toUpperCase());
    }

    /**
     * 是否终态.
     *
     * @return true 表示已结束
     */
    public boolean isFinished() {
        return this != RUNNING;
    }
}
