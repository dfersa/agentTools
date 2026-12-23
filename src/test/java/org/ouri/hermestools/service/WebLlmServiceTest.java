package org.ouri.hermestools.service;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
import org.ouri.hermestools.service.impl.ConversationServiceImpl;
import org.ouri.hermestools.service.impl.WebLlmServiceImpl;
import org.ouri.hermestools.store.JsonConversationRepository;
import org.ouri.hermestools.store.JsonWebMessageRepository;
import org.ouri.hermestools.store.WebMessageRepository;
import org.ouri.hermestools.webllm.Channel;
import org.ouri.hermestools.webllm.ChannelReply;
import org.ouri.hermestools.webllm.impl.UnimplementedChannel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 网页端大模型服务单元测试(FakeChannel,不触碰真实网页).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
class WebLlmServiceTest {

    /** 每个用例独立的临时数据目录 */
    @TempDir
    Path tempDir;

    private AppProperties properties;
    private WebMessageRepository webMessageRepository;
    private ConversationService conversationService;
    private FakeChannel fakeChannel;
    private WebLlmService webLlmService;

    /**
     * 每个用例前重建服务实例(隔离数据).
     */
    @BeforeEach
    void setUp() {
        properties = new AppProperties();
        properties.setDataDir(tempDir.toString());
        webMessageRepository = new JsonWebMessageRepository(properties);
        conversationService = new ConversationServiceImpl(new JsonConversationRepository(properties));
        fakeChannel = new FakeChannel("fake", "假渠道", 0, null);
        webLlmService = new WebLlmServiceImpl(List.of(fakeChannel),
                webMessageRepository, conversationService, properties);
    }

    @Test
    void testSendAndPollDone() throws Exception {
        WebMessage sent = webLlmService.sendMessage("fake", new WebMessageSendRequest("你好,介绍一下自己"));
        assertEquals(WebMessageStatus.RUNNING, sent.getStatus());
        assertNotNull(sent.getConversationId());

        WebMessage finished = awaitTerminal(sent.getId(), 5);
        assertEquals(WebMessageStatus.DONE, finished.getStatus());
        assertEquals("fake reply:你好,介绍一下自己", finished.getReply());
        assertNull(finished.getError());
        assertNotNull(finished.getFinishedAt());
        assertTrue(finished.getDurationMs() >= 0);

        // 对话计时联动:COMPLETED
        Conversation conversation = conversationService.getById(finished.getConversationId());
        assertEquals(ConversationStatus.COMPLETED, conversation.getStatus());
        assertEquals(ConversationType.WEB_LLM, conversation.getType());
        assertEquals(sent.getId(), conversation.getRefId());
    }

    @Test
    void testSendFailureMarksMessageAndConversation() throws Exception {
        FakeChannel failing = new FakeChannel("failing", "失败渠道", 0,
                new BizException(ErrorCode.LOGIN_REQUIRED, "渠道未登录"));
        WebLlmService service = new WebLlmServiceImpl(List.of(failing),
                webMessageRepository, conversationService, properties);

        WebMessage sent = service.sendMessage("failing", new WebMessageSendRequest("内容"));
        WebMessage finished = awaitTerminalViaService(service, sent.getId(), 5);
        assertEquals(WebMessageStatus.FAILED, finished.getStatus());
        assertNotNull(finished.getError());
        assertNull(finished.getReply());

        Conversation conversation = conversationService.getById(finished.getConversationId());
        assertEquals(ConversationStatus.FAILED, conversation.getStatus());
    }

    @Test
    void testBusyChannelRejected() throws Exception {
        FakeChannel slow = new FakeChannel("slow", "慢渠道", 800, null);
        WebLlmService service = new WebLlmServiceImpl(List.of(slow),
                webMessageRepository, conversationService, properties);

        WebMessage first = service.sendMessage("slow", new WebMessageSendRequest("第一条"));
        BizException e = assertThrows(BizException.class,
                () -> service.sendMessage("slow", new WebMessageSendRequest("第二条")));
        assertEquals(ErrorCode.CHANNEL_BUSY, e.getErrorCode());

        // 等第一条完成,渠道恢复空闲
        awaitTerminalViaService(service, first.getId(), 8);
    }

    @Test
    void testUnimplementedAndMissingChannel() {
        Channel qwen = new UnimplementedChannel("qwen", "通义千问");
        WebLlmService service = new WebLlmServiceImpl(List.of(qwen),
                webMessageRepository, conversationService, properties);

        BizException notReady = assertThrows(BizException.class,
                () -> service.sendMessage("qwen", new WebMessageSendRequest("内容")));
        assertEquals(ErrorCode.CHANNEL_NOT_READY, notReady.getErrorCode());

        BizException missing = assertThrows(BizException.class,
                () -> service.sendMessage("no-such", new WebMessageSendRequest("内容")));
        assertEquals(ErrorCode.CHANNEL_NOT_FOUND, missing.getErrorCode());
    }

    @Test
    void testDisabledChannelRejected() {
        // 注意:channelProps 的 getOrDefault 不落盘,禁用必须显式写入配置 map
        AppProperties.WebLlm.Channel disabled = new AppProperties.WebLlm.Channel();
        disabled.setEnabled(false);
        properties.getWebLlm().getChannels().put("fake", disabled);
        BizException e = assertThrows(BizException.class,
                () -> webLlmService.sendMessage("fake", new WebMessageSendRequest("内容")));
        assertEquals(ErrorCode.CHANNEL_NOT_READY, e.getErrorCode());
    }

    @Test
    void testListChannels() throws Exception {
        Channel qwen = new UnimplementedChannel("qwen", "通义千问");
        WebLlmService service = new WebLlmServiceImpl(List.of(fakeChannel, qwen),
                webMessageRepository, conversationService, properties);

        List<ChannelInfo> channels = service.listChannels();
        assertEquals(2, channels.size());
        ChannelInfo fake = channels.get(0);
        assertEquals("fake", fake.getId());
        assertTrue(fake.isImplemented());
        assertTrue(fake.isEnabled());
        ChannelInfo qwenInfo = channels.get(1);
        assertEquals("qwen", qwenInfo.getId());
        assertTrue(!qwenInfo.isImplemented());
    }

    @Test
    void testReconcileStaleRunningOnRestart() {
        // 直接制造一条服务中断遗留的 RUNNING 消息
        WebMessage stale = new WebMessage();
        stale.setId("stale-1");
        stale.setChannelId("fake");
        stale.setContent("中断前内容");
        stale.setStatus(WebMessageStatus.RUNNING);
        stale.setCreatedAt(java.time.Instant.now());
        stale.setConversationId("stale-conv");
        webMessageRepository.save(stale);
        conversationService.start(ConversationType.WEB_LLM, "fake", "中断前内容", "stale-1");

        // 模拟重启:重建服务并触发收尾(手动 new 不执行 @PostConstruct)
        WebLlmService restarted = new WebLlmServiceImpl(List.of(fakeChannel),
                webMessageRepository, conversationService, properties);
        ((WebLlmServiceImpl) restarted).reconcileStaleRunning();

        WebMessage loaded = restarted.getMessage("stale-1");
        assertEquals(WebMessageStatus.FAILED, loaded.getStatus());
        assertTrue(loaded.getError().contains("服务重启"));
    }

    @Test
    void testGetMessageNotFound() {
        BizException e = assertThrows(BizException.class, () -> webLlmService.getMessage("not-exist"));
        assertEquals(ErrorCode.NOT_FOUND, e.getErrorCode());
    }

    /**
     * 在服务上轮询等待消息终态.
     *
     * @param service        服务
     * @param messageId      消息主键
     * @param timeoutSeconds 最长等待秒数
     * @return 终态消息
     */
    private WebMessage awaitTerminalViaService(WebLlmService service, String messageId, int timeoutSeconds)
            throws Exception {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        WebMessage message = service.getMessage(messageId);
        while (!message.getStatus().isFinished() && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
            message = service.getMessage(messageId);
        }
        return message;
    }

    /**
     * 轮询等待消息终态(本用例默认服务).
     *
     * @param messageId      消息主键
     * @param timeoutSeconds 最长等待秒数
     * @return 终态消息
     * @throws Exception 等待中断
     */
    private WebMessage awaitTerminal(String messageId, int timeoutSeconds) throws Exception {
        return awaitTerminalViaService(webLlmService, messageId, timeoutSeconds);
    }

    /**
     * 测试假渠道.
     */
    private static final class FakeChannel implements Channel {

        private final String channelId;
        private final String name;
        private final long workMillis;
        private final RuntimeException failure;
        private boolean sessionOpened;

        /**
         * 构造器.
         *
         * @param channelId  渠道 id
         * @param name       显示名
         * @param workMillis 模拟耗时(毫秒,0 立即完成)
         * @param failure    ask 时抛出的异常(null 表示成功)
         */
        private FakeChannel(String channelId, String name, long workMillis, RuntimeException failure) {
            this.channelId = channelId;
            this.name = name;
            this.workMillis = workMillis;
            this.failure = failure;
        }

        /** {@inheritDoc} */
        @Override
        public String id() {
            return channelId;
        }

        /** {@inheritDoc} */
        @Override
        public String displayName() {
            return name;
        }

        /** {@inheritDoc} */
        @Override
        public boolean implemented() {
            return true;
        }

        /** {@inheritDoc} */
        @Override
        public ChannelReply ask(String content) {
            try {
                TimeUnit.MILLISECONDS.sleep(workMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (failure != null) {
                throw failure;
            }
            return new ChannelReply("fake reply:" + content, workMillis);
        }

        /** {@inheritDoc} */
        @Override
        public void openSession() {
            sessionOpened = true;
        }

        /** {@inheritDoc} */
        @Override
        public void closeSession() {
            sessionOpened = false;
        }
    }
}
