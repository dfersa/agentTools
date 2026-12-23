package org.ouri.hermestools.service.impl;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.Conversation;
import org.ouri.hermestools.model.domain.WebMessage;
import org.ouri.hermestools.model.dto.WebMessageSendRequest;
import org.ouri.hermestools.model.enums.ConversationStatus;
import org.ouri.hermestools.model.enums.ConversationType;
import org.ouri.hermestools.model.enums.WebMessageStatus;
import org.ouri.hermestools.model.vo.ChannelInfo;
import org.ouri.hermestools.service.ConversationService;
import org.ouri.hermestools.service.WebLlmService;
import org.ouri.hermestools.store.WebMessageRepository;
import org.ouri.hermestools.webllm.Channel;
import org.ouri.hermestools.webllm.ChannelReply;

/**
 * 网页端大模型服务实现.
 * <p>
 * 每渠道一个单线程 worker(页面状态有会话性,同渠道必须串行;跨渠道互不阻塞);
 * ask 超时由渠道实现内部守护;运行中消息映射保内存,重启遗留的 RUNNING 记录启动时收尾。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Service
public class WebLlmServiceImpl implements WebLlmService {

    private static final Logger LOGGER = LoggerFactory.getLogger(WebLlmServiceImpl.class);

    /** 渠道 id -> 渠道(保持注入顺序) */
    private final Map<String, Channel> channels = new LinkedHashMap<>();

    /** 渠道 id -> 运行中的消息 id */
    private final Map<String, String> runningByChannel = new ConcurrentHashMap<>();

    /** 渠道 id -> 单线程 worker */
    private final Map<String, ExecutorService> workers = new ConcurrentHashMap<>();

    private final WebMessageRepository webMessageRepository;
    private final ConversationService conversationService;
    private final AppProperties properties;

    /**
     * 构造器.
     *
     * @param channelList          Spring 注入的全部渠道 Bean
     * @param webMessageRepository 网页消息仓储
     * @param conversationService  对话计时服务
     * @param properties           应用配置
     */
    public WebLlmServiceImpl(List<Channel> channelList,
                             WebMessageRepository webMessageRepository,
                             ConversationService conversationService,
                             AppProperties properties) {
        for (Channel channel : channelList) {
            this.channels.put(channel.id(), channel);
        }
        this.webMessageRepository = webMessageRepository;
        this.conversationService = conversationService;
        this.properties = properties;
    }

    /** {@inheritDoc} */
    @Override
    public List<ChannelInfo> listChannels() {
        List<ChannelInfo> result = new ArrayList<>(channels.size());
        for (Channel channel : channels.values()) {
            ChannelInfo info = new ChannelInfo();
            info.setId(channel.id());
            info.setName(channel.displayName());
            info.setImplemented(channel.implemented());
            info.setEnabled(properties.getWebLlm().channelProps(channel.id()).isEnabled());
            info.setBusy(runningByChannel.containsKey(channel.id()));
            result.add(info);
        }
        return result;
    }

    /** {@inheritDoc} */
    @Override
    public WebMessage sendMessage(String channelId, WebMessageSendRequest request) {
        Channel channel = channelOrThrow(channelId);
        ensureUsable(channel);
        ensureIdle(channelId);

        WebMessage message = new WebMessage();
        message.setId(UUID.randomUUID().toString());
        message.setChannelId(channelId);
        message.setContent(request.content());
        message.setStatus(WebMessageStatus.RUNNING);
        message.setCreatedAt(Instant.now());
        Conversation conversation = conversationService.start(
                ConversationType.WEB_LLM, channelId, request.content(), message.getId());
        message.setConversationId(conversation.getId());
        webMessageRepository.save(message);

        // 快照必须在提交 worker 之前:worker 完成后即改写 message 对象
        WebMessage result = snapshotMessage(message);
        runningByChannel.put(channelId, message.getId());
        worker(channelId).submit(() -> runAsk(channel, message));
        LOGGER.info("网页消息已受理, messageId={}, channel={}", message.getId(), channelId);
        return result;
    }

    /** {@inheritDoc} */
    @Override
    public WebMessage getMessage(String messageId) {
        return webMessageRepository.findById(messageId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "消息不存在: " + messageId));
    }

    /** {@inheritDoc} */
    @Override
    public void openSession(String channelId) {
        Channel channel = channelOrThrow(channelId);
        ensureImplemented(channel);
        runOnWorker(channelId, channel::openSession);
        LOGGER.info("渠道会话已打开(请人工登录), channel={}", channelId);
    }

    /** {@inheritDoc} */
    @Override
    public void closeSession(String channelId) {
        Channel channel = channelOrThrow(channelId);
        ensureImplemented(channel);
        runOnWorker(channelId, channel::closeSession);
    }

    /**
     * 启动时收尾:上次进程中断遗留的 RUNNING 消息标记 FAILED,并联动对话计时.
     */
    @PostConstruct
    public void reconcileStaleRunning() {
        List<WebMessage> stale = webMessageRepository.findAll().stream()
                .filter(m -> m.getStatus() == WebMessageStatus.RUNNING)
                .toList();
        for (WebMessage message : stale) {
            failMessage(message, "服务重启导致消息中断");
            conversationService.findOngoingByRefId(message.getId())
                    .ifPresent(conversation ->
                            conversationService.finish(conversation.getId(), ConversationStatus.FAILED));
        }
        if (!stale.isEmpty()) {
            LOGGER.warn("收尾 {} 条服务重启遗留的 RUNNING 网页消息", stale.size());
        }
    }

    /**
     * worker 任务:执行 ask 并完成消息与对话收尾.
     *
     * @param channel 渠道
     * @param message 消息记录
     */
    private void runAsk(Channel channel, WebMessage message) {
        try {
            ChannelReply reply = channel.ask(message.getContent());
            message.setReply(reply.content());
            message.setStatus(WebMessageStatus.DONE);
            message.setDurationMs(reply.durationMs());
            message.setFinishedAt(Instant.now());
            webMessageRepository.save(message);
            conversationService.finish(message.getConversationId(), ConversationStatus.COMPLETED);
            LOGGER.info("网页消息完成, messageId={}, durationMs={}", message.getId(), reply.durationMs());
        } catch (BizException e) {
            LOGGER.warn("网页消息失败, messageId={}, code={}, msg={}",
                    message.getId(), e.getErrorCode().getCode(), e.getMessage());
            failMessage(message, e.getMessage());
            conversationService.finish(message.getConversationId(), ConversationStatus.FAILED);
        } catch (Exception e) {
            LOGGER.error("网页消息未知异常, messageId={}", message.getId(), e);
            failMessage(message, "未知异常: " + e.getMessage());
            conversationService.finish(message.getConversationId(), ConversationStatus.FAILED);
        } finally {
            runningByChannel.remove(channel.id());
        }
    }

    /**
     * 标记消息失败并落盘.
     *
     * @param message 消息记录
     * @param error   失败原因
     */
    private void failMessage(WebMessage message, String error) {
        message.setStatus(WebMessageStatus.FAILED);
        message.setError(error);
        message.setFinishedAt(Instant.now());
        webMessageRepository.save(message);
    }

    /**
     * 消息快照(复制字段,与 worker 线程的写路径解耦).
     *
     * @param source 源消息
     * @return 独立副本
     */
    private WebMessage snapshotMessage(WebMessage source) {
        WebMessage copy = new WebMessage();
        copy.setId(source.getId());
        copy.setChannelId(source.getChannelId());
        copy.setContent(source.getContent());
        copy.setStatus(source.getStatus());
        copy.setReply(source.getReply());
        copy.setError(source.getError());
        copy.setConversationId(source.getConversationId());
        copy.setCreatedAt(source.getCreatedAt());
        copy.setFinishedAt(source.getFinishedAt());
        copy.setDurationMs(source.getDurationMs());
        return copy;
    }

    /**
     * 在渠道 worker 上执行(与 ask 串行,避免页面并发访问).
     *
     * @param channelId 渠道 id
     * @param task      任务
     */
    private void runOnWorker(String channelId, Runnable task) {
        try {
            worker(channelId).submit(task).get(60, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof BizException bizException) {
                throw bizException;
            }
            throw new BizException(ErrorCode.INTERNAL_ERROR, "渠道操作失败: " + cause.getMessage());
        } catch (TimeoutException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "渠道操作超时");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.INTERNAL_ERROR, "渠道操作被中断");
        }
    }

    /**
     * 取渠道(不存在抛 CHANNEL_NOT_FOUND).
     *
     * @param channelId 渠道 id
     * @return 渠道
     */
    private Channel channelOrThrow(String channelId) {
        Channel channel = channels.get(channelId);
        if (channel == null) {
            throw new BizException(ErrorCode.CHANNEL_NOT_FOUND, "渠道不存在: " + channelId);
        }
        return channel;
    }

    /**
     * 渠道可用性校验(已实现且已启用).
     *
     * @param channel 渠道
     */
    private void ensureUsable(Channel channel) {
        ensureImplemented(channel);
        if (!properties.getWebLlm().channelProps(channel.id()).isEnabled()) {
            throw new BizException(ErrorCode.CHANNEL_NOT_READY, "渠道未启用: " + channel.id());
        }
    }

    /**
     * 渠道实现校验.
     *
     * @param channel 渠道
     */
    private void ensureImplemented(Channel channel) {
        if (!channel.implemented()) {
            throw new BizException(ErrorCode.CHANNEL_NOT_READY, "渠道尚未实现: " + channel.id());
        }
    }

    /**
     * 渠道空闲校验.
     *
     * @param channelId 渠道 id
     */
    private void ensureIdle(String channelId) {
        if (runningByChannel.containsKey(channelId)) {
            throw new BizException(ErrorCode.CHANNEL_BUSY,
                    "该渠道已有未完成的消息: " + runningByChannel.get(channelId));
        }
    }

    /**
     * 取/建渠道 worker(单线程守护).
     *
     * @param channelId 渠道 id
     * @return worker
     */
    private ExecutorService worker(String channelId) {
        return workers.computeIfAbsent(channelId, id -> Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "webllm-worker-" + id);
            thread.setDaemon(true);
            return thread;
        }));
    }

    /**
     * 释放资源:停 worker,关闭各渠道会话.
     */
    @PreDestroy
    public void shutdown() {
        workers.values().forEach(ExecutorService::shutdown);
        for (ExecutorService worker : workers.values()) {
            try {
                if (!worker.awaitTermination(10, TimeUnit.SECONDS)) {
                    worker.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                worker.shutdownNow();
            }
        }
        for (Channel channel : channels.values()) {
            try {
                channel.closeSession();
            } catch (RuntimeException e) {
                LOGGER.warn("渠道关闭异常: channel={}, msg={}", channel.id(), e.getMessage());
            }
        }
        LOGGER.info("网页渠道资源已释放");
    }
}
