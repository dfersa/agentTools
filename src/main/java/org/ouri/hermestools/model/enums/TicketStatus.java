package org.ouri.hermestools.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 工单状态枚举.
 * <p>
 * 状态机:PENDING -&gt; RUNNING -&gt; DONE / FAILED / CANCELLED;
 * 终态工单可再次派单(产生新 run,旧 run 保留在历史)。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
public enum TicketStatus {

    /** 待派单 */
    PENDING,
    /** 运行中 */
    RUNNING,
    /** 完成(进程正常退出且报告存在) */
    DONE,
    /** 失败 */
    FAILED,
    /** 人工停止 */
    CANCELLED;

    /**
     * JSON 序列化值:小写字符串(pending/running/done/failed/cancelled).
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
    public static TicketStatus fromValue(String value) {
        return valueOf(value.toUpperCase());
    }
}
