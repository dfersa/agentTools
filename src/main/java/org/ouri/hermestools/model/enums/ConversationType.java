package org.ouri.hermestools.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 对话类型枚举.
 * <p>
 * HermesTools 是所有对话的中转方,凡经它调度的对话都会自动计时:
 * 子 bot 派单的整次会话、网页端大模型的单条消息往返。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public enum ConversationType {

    /** 子 bot 派单(一次 run 一次会话) */
    SUBBOT_DISPATCH,
    /** 网页端大模型消息往返(一条消息一次会话) */
    WEB_LLM;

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
     * @param value 类型值
     * @return 对应枚举
     * @throws IllegalArgumentException 非法值
     */
    @JsonCreator
    public static ConversationType fromValue(String value) {
        return valueOf(value.toUpperCase());
    }
}
