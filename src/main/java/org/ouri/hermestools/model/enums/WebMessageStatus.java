package org.ouri.hermestools.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 网页大模型消息状态枚举.
 * <p>
 * 状态机:RUNNING(发送并等待回复中)-&gt; DONE / FAILED。
 * GET /api/webllm/messages/{id} 是 Hermes 的 await 轮询面。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public enum WebMessageStatus {

    /** 发送并等待回复中 */
    RUNNING,
    /** 已收到回复 */
    DONE,
    /** 失败(未登录/超时/页面异常) */
    FAILED;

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
    public static WebMessageStatus fromValue(String value) {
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
