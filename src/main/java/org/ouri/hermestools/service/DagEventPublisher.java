package org.ouri.hermestools.service;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import tools.jackson.databind.ObjectMapper;

/**
 * DAG SSE 事件广播器(契约 §2:六类事件,标准 SSE 帧).
 * <p>
 * 订阅 = 注册 SseEmitter;发布 = 对全部在线订阅者发
 * {@code event: <类型>\ndata: <单行 JSON>\n\n}。客户端断开不影响业务;
 * 心跳用 SSE 注释帧(30 秒),防中间层断连,不算契约事件。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Component
public class DagEventPublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(DagEventPublisher.class);

    /** 心跳间隔(秒) */
    private static final long HEARTBEAT_SECONDS = 30;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<SseEmitter> subscribers = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "dag-sse-heartbeat");
        thread.setDaemon(true);
        return thread;
    });

    /**
     * 构造器:启动心跳(对不活跃 emitter 发注释帧,失败即摘除).
     */
    public DagEventPublisher() {
        heartbeat.scheduleWithFixedDelay(this::beat, HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    /**
     * 订阅事件流.
     *
     * @return 已注册的 emitter(完成/超时/断开自动摘除)
     */
    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitter.onCompletion(() -> subscribers.remove(emitter));
        emitter.onTimeout(() -> subscribers.remove(emitter));
        emitter.onError(e -> subscribers.remove(emitter));
        subscribers.add(emitter);
        return emitter;
    }

    /**
     * 广播契约事件(单行 JSON data).
     *
     * @param event 事件类型(node.state/node.comment/node.result/node.update/task.state/task.done)
     * @param data  事件数据(按契约结构序列化为单行 JSON)
     */
    public void publish(String event, Object data) {
        for (SseEmitter emitter : subscribers) {
            try {
                emitter.send(SseEmitter.event().name(event)
                        .data(objectMapper.writeValueAsString(data)));
            } catch (IOException | IllegalStateException e) {
                subscribers.remove(emitter);
                LOGGER.debug("SSE 订阅者移除: {}", e.getMessage());
            }
        }
    }

    /**
     * 在线订阅数(观测用).
     *
     * @return 订阅者数量
     */
    public int subscriberCount() {
        return subscribers.size();
    }

    /**
     * 心跳:对全部订阅者发 SSE 注释帧(非契约事件).
     */
    private void beat() {
        for (SseEmitter emitter : subscribers) {
            try {
                emitter.send(SseEmitter.event().comment("ping"));
            } catch (IOException | IllegalStateException e) {
                subscribers.remove(emitter);
            }
        }
    }
}
