package org.ouri.hermestools.service.impl;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.annotation.PostConstruct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.model.domain.Conversation;
import org.ouri.hermestools.model.enums.ConversationStatus;
import org.ouri.hermestools.model.enums.ConversationType;
import org.ouri.hermestools.model.vo.ConversationStats;
import org.ouri.hermestools.service.ConversationService;
import org.ouri.hermestools.store.ConversationRepository;

/**
 * 对话计时服务实现.
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Service
public class ConversationServiceImpl implements ConversationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConversationServiceImpl.class);

    /** 主题摘要最大长度 */
    private static final int SUBJECT_MAX_LENGTH = 200;

    /** 上次进程中断遗留的 ONGOING 记录,按启动时刻收尾 */
    private static final ConversationStatus STALE_STATUS = ConversationStatus.FAILED;

    private final ConversationRepository conversationRepository;

    /**
     * 构造器.
     *
     * @param conversationRepository 对话记录仓储
     */
    public ConversationServiceImpl(ConversationRepository conversationRepository) {
        this.conversationRepository = conversationRepository;
    }

    /**
     * 启动时收尾:上次进程中断遗留的 ONGOING 记录标记为 FAILED,避免永久悬挂.
     */
    @PostConstruct
    public void reconcileStaleOngoing() {
        List<Conversation> stale = conversationRepository.findAll().stream()
                .filter(c -> c.getStatus() == ConversationStatus.ONGOING)
                .collect(Collectors.toList());
        for (Conversation conversation : stale) {
            conversation.setStatus(STALE_STATUS);
            conversation.setFinishedAt(Instant.now());
            conversation.setDurationMs(Duration.between(conversation.getStartedAt(),
                    conversation.getFinishedAt()).toMillis());
            conversationRepository.save(conversation);
        }
        if (!stale.isEmpty()) {
            LOGGER.warn("收尾 {} 条上次进程中断遗留的 ONGOING 对话记录, 已标记为 {}", stale.size(), STALE_STATUS);
        }
    }

    /** {@inheritDoc} */
    @Override
    public Conversation start(ConversationType type, String channel, String subject, String refId) {
        Conversation conversation = new Conversation();
        conversation.setId(UUID.randomUUID().toString());
        conversation.setType(type);
        conversation.setChannel(channel);
        conversation.setSubject(truncate(subject));
        conversation.setStatus(ConversationStatus.ONGOING);
        conversation.setStartedAt(Instant.now());
        conversation.setRefId(refId);
        Conversation saved = conversationRepository.save(conversation);
        LOGGER.info("对话开始计时, type={}, channel={}, refId={}", type, channel, refId);
        return saved;
    }

    /** {@inheritDoc} */
    @Override
    public Conversation finish(String id, ConversationStatus status) {
        Conversation conversation = getById(id);
        if (conversation.getStatus().isFinished()) {
            LOGGER.warn("对话重复结束, 忽略本次, id={}, 当前状态={}", id, conversation.getStatus());
            return conversation;
        }
        conversation.setStatus(status);
        conversation.setFinishedAt(Instant.now());
        conversation.setDurationMs(Duration.between(conversation.getStartedAt(),
                conversation.getFinishedAt()).toMillis());
        Conversation saved = conversationRepository.save(conversation);
        LOGGER.info("对话结束计时, id={}, status={}, durationMs={}", id, status, saved.getDurationMs());
        return saved;
    }

    /** {@inheritDoc} */
    @Override
    public Conversation getById(String id) {
        return conversationRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "对话记录不存在: " + id));
    }

    /** {@inheritDoc} */
    @Override
    public Optional<Conversation> findOngoingByRefId(String refId) {
        return conversationRepository.findAll().stream()
                .filter(c -> refId != null && refId.equals(c.getRefId()))
                .filter(c -> c.getStatus() == ConversationStatus.ONGOING)
                .findFirst();
    }

    /** {@inheritDoc} */
    @Override
    public List<Conversation> list(ConversationType type, Integer limit) {
        List<Conversation> result = conversationRepository.findAll();
        if (type != null) {
            result = result.stream()
                    .filter(c -> c.getType() == type)
                    .collect(Collectors.toList());
        }
        if (limit != null && limit > 0 && result.size() > limit) {
            result = new ArrayList<>(result.subList(0, limit));
        }
        return result;
    }

    /** {@inheritDoc} */
    @Override
    public ConversationStats stats() {
        List<Conversation> all = conversationRepository.findAll();
        Map<ConversationType, List<Conversation>> grouped = all.stream()
                .collect(Collectors.groupingBy(Conversation::getType,
                        () -> new EnumMap<>(ConversationType.class), Collectors.toList()));

        List<ConversationStats.TypeStat> byType = new ArrayList<>(grouped.size());
        for (Map.Entry<ConversationType, List<Conversation>> entry : grouped.entrySet()) {
            byType.add(buildTypeStat(entry.getKey(), entry.getValue()));
        }

        ConversationStats stats = new ConversationStats();
        stats.setTotal(all.size());
        stats.setByType(byType);
        return stats;
    }

    /**
     * 构建单类型统计项.
     *
     * @param type  对话类型
     * @param items 该类型对话列表
     * @return 统计项
     */
    private ConversationStats.TypeStat buildTypeStat(ConversationType type, List<Conversation> items) {
        ConversationStats.TypeStat stat = new ConversationStats.TypeStat();
        stat.setType(type);
        stat.setTotal(items.size());
        long totalDurationMs = 0L;
        long finishedCount = 0L;
        for (Conversation conversation : items) {
            switch (conversation.getStatus()) {
                case ONGOING -> stat.setOngoing(stat.getOngoing() + 1);
                case COMPLETED -> stat.setCompleted(stat.getCompleted() + 1);
                case FAILED -> stat.setFailed(stat.getFailed() + 1);
                case CANCELLED -> stat.setCancelled(stat.getCancelled() + 1);
                default -> throw new IllegalStateException("未知对话状态: " + conversation.getStatus());
            }
            if (conversation.getStatus().isFinished() && conversation.getDurationMs() != null) {
                totalDurationMs += conversation.getDurationMs();
                finishedCount++;
            }
        }
        stat.setTotalDurationMs(totalDurationMs);
        if (finishedCount > 0) {
            stat.setAvgDurationMs(totalDurationMs / finishedCount);
        }
        return stat;
    }

    /**
     * 截断主题摘要.
     *
     * @param subject 原始主题
     * @return 截断后的主题
     */
    private String truncate(String subject) {
        if (subject == null || subject.length() <= SUBJECT_MAX_LENGTH) {
            return subject;
        }
        return subject.substring(0, SUBJECT_MAX_LENGTH) + "...";
    }
}
