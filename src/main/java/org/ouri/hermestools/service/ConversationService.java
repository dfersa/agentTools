package org.ouri.hermestools.service;

import java.util.List;
import java.util.Optional;

import org.ouri.hermestools.model.domain.Conversation;
import org.ouri.hermestools.model.enums.ConversationStatus;
import org.ouri.hermestools.model.enums.ConversationType;
import org.ouri.hermestools.model.vo.ConversationStats;

/**
 * 对话计时服务.
 * <p>
 * 派单与网页渠道模块在对话开始/结束时各调一次,由本服务自动计时并落盘。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public interface ConversationService {

    /**
     * 开始一次对话计时.
     *
     * @param type    对话类型
     * @param channel 通道(子 bot 名或网页渠道 id)
     * @param subject 主题摘要(内部自动截断)
     * @param refId   关联业务主键(RunRecord id 或 WebMessage id)
     * @return 已落盘的对话记录(ONGOING)
     */
    Conversation start(ConversationType type, String channel, String subject, String refId);

    /**
     * 结束一次对话计时(幂等:重复结束只记警告不重复计时).
     *
     * @param id     对话主键
     * @param status 终态(COMPLETED/FAILED/CANCELLED)
     * @return 结束后的对话记录
     */
    Conversation finish(String id, ConversationStatus status);

    /**
     * 按主键查询.
     *
     * @param id 对话主键
     * @return 对话记录
     */
    Conversation getById(String id);

    /**
     * 按关联业务主键查找进行中的对话(服务重启收尾用).
     *
     * @param refId 业务主键(RunRecord id 或 WebMessage id)
     * @return 对话记录
     */
    Optional<Conversation> findOngoingByRefId(String refId);

    /**
     * 对话列表(按开始时间倒序).
     *
     * @param type  类型过滤(可为 null)
     * @param limit 最大条数(可为 null 表示不限)
     * @return 对话记录列表
     */
    List<Conversation> list(ConversationType type, Integer limit);

    /**
     * 分类型统计.
     *
     * @return 统计结果
     */
    ConversationStats stats();
}
