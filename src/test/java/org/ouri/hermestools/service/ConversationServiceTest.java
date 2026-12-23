package org.ouri.hermestools.service;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.Conversation;
import org.ouri.hermestools.model.enums.ConversationStatus;
import org.ouri.hermestools.model.enums.ConversationType;
import org.ouri.hermestools.model.vo.ConversationStats;
import org.ouri.hermestools.service.impl.ConversationServiceImpl;
import org.ouri.hermestools.store.JsonConversationRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对话计时服务单元测试.
 *
 * @author HermesTools
 * @date 2026-11-21
 */
class ConversationServiceTest {

    /** 每个用例独立的临时数据目录 */
    @TempDir
    Path tempDir;

    private ConversationService conversationService;

    /**
     * 每个用例前重建服务实例(隔离数据).
     */
    @BeforeEach
    void setUp() {
        conversationService = newService();
    }

    /**
     * 新建指向临时目录的服务实例.
     *
     * @return 服务实例
     */
    private ConversationService newService() {
        AppProperties properties = new AppProperties();
        properties.setDataDir(tempDir.toString());
        return new ConversationServiceImpl(new JsonConversationRepository(properties));
    }

    @Test
    void testStartCreatesOngoingRecord() {
        Conversation conversation = conversationService.start(
                ConversationType.SUBBOT_DISPATCH, "code", "ping 工单", "run-1");
        assertEquals(ConversationStatus.ONGOING, conversation.getStatus());
        assertEquals(ConversationType.SUBBOT_DISPATCH, conversation.getType());
        assertEquals("code", conversation.getChannel());
        assertEquals("run-1", conversation.getRefId());
        assertNotNull(conversation.getStartedAt());
        assertNull(conversation.getFinishedAt());
        assertNull(conversation.getDurationMs());
    }

    @Test
    void testFinishComputesDuration() throws InterruptedException {
        Conversation conversation = conversationService.start(
                ConversationType.WEB_LLM, "deepseek", "你好", "msg-1");
        Thread.sleep(20);
        Conversation finished = conversationService.finish(conversation.getId(), ConversationStatus.COMPLETED);
        assertEquals(ConversationStatus.COMPLETED, finished.getStatus());
        assertNotNull(finished.getFinishedAt());
        assertNotNull(finished.getDurationMs());
        assertTrue(finished.getDurationMs() >= 0);
    }

    @Test
    void testFinishIsIdempotent() {
        Conversation conversation = conversationService.start(
                ConversationType.WEB_LLM, "deepseek", "你好", "msg-1");
        Conversation first = conversationService.finish(conversation.getId(), ConversationStatus.FAILED);
        Conversation second = conversationService.finish(conversation.getId(), ConversationStatus.COMPLETED);
        assertEquals(ConversationStatus.FAILED, second.getStatus());
        assertEquals(first.getFinishedAt(), second.getFinishedAt());
    }

    @Test
    void testSubjectTruncated() {
        String longSubject = "长".repeat(500);
        Conversation conversation = conversationService.start(
                ConversationType.WEB_LLM, "deepseek", longSubject, "msg-1");
        assertTrue(conversation.getSubject().length() <= 204);
        assertTrue(conversation.getSubject().endsWith("..."));
    }

    @Test
    void testListFilterByTypeAndLimit() {
        conversationService.start(ConversationType.SUBBOT_DISPATCH, "code", "t1", "r1");
        conversationService.start(ConversationType.WEB_LLM, "deepseek", "t2", "m1");
        conversationService.start(ConversationType.WEB_LLM, "deepseek", "t3", "m2");

        assertEquals(3, conversationService.list(null, null).size());
        assertEquals(2, conversationService.list(ConversationType.WEB_LLM, null).size());
        assertEquals(1, conversationService.list(ConversationType.WEB_LLM, 1).size());
        assertEquals(1, conversationService.list(ConversationType.SUBBOT_DISPATCH, null).size());
    }

    @Test
    void testStats() {
        Conversation a = conversationService.start(ConversationType.SUBBOT_DISPATCH, "code", "t1", "r1");
        conversationService.finish(a.getId(), ConversationStatus.COMPLETED);
        Conversation b = conversationService.start(ConversationType.WEB_LLM, "deepseek", "t2", "m1");
        conversationService.finish(b.getId(), ConversationStatus.FAILED);
        conversationService.start(ConversationType.WEB_LLM, "deepseek", "t3", "m2");

        ConversationStats stats = conversationService.stats();
        assertEquals(3, stats.getTotal());
        assertEquals(2, stats.getByType().size());

        ConversationStats.TypeStat dispatch = statOf(stats, ConversationType.SUBBOT_DISPATCH);
        assertEquals(1, dispatch.getTotal());
        assertEquals(1, dispatch.getCompleted());
        assertNotNull(dispatch.getAvgDurationMs());

        ConversationStats.TypeStat webLlm = statOf(stats, ConversationType.WEB_LLM);
        assertEquals(2, webLlm.getTotal());
        assertEquals(1, webLlm.getFailed());
        assertEquals(1, webLlm.getOngoing());
    }

    @Test
    void testFindOngoingByRefId() {
        Conversation conversation = conversationService.start(
                ConversationType.SUBBOT_DISPATCH, "code", "t1", "run-42");
        Conversation found = conversationService.findOngoingByRefId("run-42").orElseThrow();
        assertEquals(conversation.getId(), found.getId());

        conversationService.finish(conversation.getId(), ConversationStatus.COMPLETED);
        assertTrue(conversationService.findOngoingByRefId("run-42").isEmpty());
    }

    @Test
    void testGetByIdNotFound() {
        BizException e = assertThrows(BizException.class, () -> conversationService.getById("not-exist"));
        assertEquals(ErrorCode.NOT_FOUND, e.getErrorCode());
    }

    @Test
    void testPersistenceAcrossRestart() {
        Conversation conversation = conversationService.start(
                ConversationType.WEB_LLM, "deepseek", "t", "m1");
        // 模拟重启:同目录重建服务,记录应仍在
        ConversationService restarted = newService();
        Conversation loaded = restarted.getById(conversation.getId());
        assertEquals(ConversationStatus.ONGOING, loaded.getStatus());
    }

    /**
     * 取指定类型的统计项.
     *
     * @param stats 统计结果
     * @param type  类型
     * @return 统计项
     */
    private ConversationStats.TypeStat statOf(ConversationStats stats, ConversationType type) {
        return stats.getByType().stream()
                .filter(item -> item.getType() == type)
                .findFirst()
                .orElseThrow();
    }
}
