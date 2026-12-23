package org.ouri.hermestools.model.vo;

import java.util.List;

import lombok.Getter;
import lombok.Setter;

import org.ouri.hermestools.model.enums.ConversationType;

/**
 * 对话计时统计(按类型汇总).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class ConversationStats {

    /** 对话总数 */
    private long total;

    /** 分类型统计 */
    private List<TypeStat> byType;

    /**
     * 单类型统计项.
     */
    @Getter
    @Setter
    public static class TypeStat {

        /** 对话类型 */
        private ConversationType type;

        /** 该类型总数 */
        private long total;

        /** 进行中数量 */
        private long ongoing;

        /** 完成数量 */
        private long completed;

        /** 失败数量 */
        private long failed;

        /** 人工停止数量 */
        private long cancelled;

        /** 该类型总时长(毫秒,仅已结束的对话) */
        private long totalDurationMs;

        /** 平均时长(毫秒,无已结束对话时为 null) */
        private Long avgDurationMs;
    }
}
