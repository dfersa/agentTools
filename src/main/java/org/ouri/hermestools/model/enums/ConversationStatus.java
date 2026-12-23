package org.ouri.hermestools.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 对话状态枚举.
 * <p>
 * 状态机:ONGOING -&gt; COMPLETED / FAILED / CANCELLED。
 * 服务重启后仍为 ONGOING 的记录会在启动时被标记为 FAILED(进程中断,时长按当时计算)。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public enum ConversationStatus {

    /** 进行中 */
    ONGOING,
    /** 正常完成 */
    COMPLETED,
    /** 失败(超时/异常/进程退出码非 0) */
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
    public static ConversationStatus fromValue(String value) {
        return valueOf(value.toUpperCase());
    }

    /**
     * 是否终态.
     *
     * @return true 表示已结束
     */
    public boolean isFinished() {
        return this != ONGOING;
    }
}
