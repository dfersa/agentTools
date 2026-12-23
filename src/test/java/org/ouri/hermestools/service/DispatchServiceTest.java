package org.ouri.hermestools.service;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.dispatch.FakeHermesMain;
import org.ouri.hermestools.dispatch.ProcessRunner;
import org.ouri.hermestools.model.domain.Conversation;
import org.ouri.hermestools.model.domain.RunRecord;
import org.ouri.hermestools.model.domain.Ticket;
import org.ouri.hermestools.model.dto.TicketCreateRequest;
import org.ouri.hermestools.model.enums.ConversationStatus;
import org.ouri.hermestools.model.enums.ConversationType;
import org.ouri.hermestools.model.enums.RunStatus;
import org.ouri.hermestools.model.enums.TicketStatus;
import org.ouri.hermestools.model.vo.LogSlice;
import org.ouri.hermestools.service.impl.ConversationServiceImpl;
import org.ouri.hermestools.service.impl.DispatchServiceImpl;
import org.ouri.hermestools.service.impl.TicketServiceImpl;
import org.ouri.hermestools.store.JsonConversationRepository;
import org.ouri.hermestools.store.JsonRunRepository;
import org.ouri.hermestools.store.JsonTicketRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 派单服务集成测试.
 * <p>
 * 用真 Java 子进程(FakeHermesMain)替代 hermes CLI,覆盖完整状态机:
 * done(报告存在)/failed(无报告)/cancelled(人工停止)/超时 FAILED/同 bot 串行/中文输出解码。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
class DispatchServiceTest {

    /** 每个用例独立的临时数据目录 */
    @TempDir
    Path tempDir;

    private AppProperties properties;
    private TicketService ticketService;
    private ConversationService conversationService;
    private DispatchService dispatchService;

    /**
     * 每个用例前重建服务实例(隔离数据).
     */
    @BeforeEach
    void setUp() {
        properties = new AppProperties();
        properties.setDataDir(tempDir.toString());
        properties.setBots(List.of("code", "sleepbot"));
        properties.setHermesCliPath(javaProcessBinary());
        properties.setHermesChatArgs("-cp," + testClassesDir() + ","
                + "org.ouri.hermestools.dispatch.FakeHermesMain,{bot},{prompt}");
        properties.setRunTimeoutMinutes(10);

        ticketService = new TicketServiceImpl(new JsonTicketRepository(properties), properties);
        conversationService = new ConversationServiceImpl(new JsonConversationRepository(properties));
        dispatchService = new DispatchServiceImpl(new JsonRunRepository(properties), ticketService,
                conversationService, new ProcessRunner(), properties);
    }

    /**
     * 用例收尾:杀掉可能残留的 sleepbot 进程(避免 15 秒慢进程拖垮用例).
     */
    @AfterEach
    void tearDown() {
        dispatchService.listRuns(null, RunStatus.RUNNING)
                .forEach(run -> dispatchService.stop(run.getId()));
    }

    @Test
    void testDispatchDoneBranch() {
        Ticket ticket = ticketService.create(new TicketCreateRequest("code", "ping", "回复 OK"));
        RunRecord record = dispatchService.dispatch(ticket.getId());
        assertEquals(RunStatus.RUNNING, record.getStatus());
        assertNotNull(record.getWorkDir());

        RunRecord finished = awaitTerminal(record.getId(), 20);
        assertEquals(RunStatus.DONE, finished.getStatus());
        assertEquals(0, finished.getExitCode());
        assertNotNull(finished.getFinishedAt());
        assertTrue(finished.getResultSummary().contains("FAKE REPORT"));
        assertTrue(finished.getResultSummary().contains("中文报告内容"));

        // 工单与对话联动
        assertEquals(TicketStatus.DONE, ticketService.getById(ticket.getId()).getStatus());
        Conversation conversation = conversationService.findOngoingByRefId(record.getId())
                .orElseGet(() -> conversationService.list(ConversationType.SUBBOT_DISPATCH, 1).get(0));
        assertEquals(ConversationStatus.COMPLETED, conversation.getStatus());
        assertNotNull(conversation.getDurationMs());
    }

    @Test
    void testDispatchFailedBranchWithoutReply() {
        // 用 java -version 当 CLI:立即正常退出(0)但从不写 reply.md → 应判 FAILED
        properties.setHermesChatArgs("-version");
        Ticket ticket = ticketService.create(new TicketCreateRequest("code", "broken", "内容"));
        RunRecord record = dispatchService.dispatch(ticket.getId());

        RunRecord finished = awaitTerminal(record.getId(), 20);
        assertEquals(RunStatus.FAILED, finished.getStatus());
        assertEquals(0, finished.getExitCode());
        assertTrue(finished.getNote().contains("reply.md"));
        assertEquals(TicketStatus.FAILED, ticketService.getById(ticket.getId()).getStatus());
    }

    @Test
    void testDispatchToMissingCli() {
        properties.setHermesCliPath(tempDir.resolve("no-such-cli.exe").toString());
        Ticket ticket = ticketService.create(new TicketCreateRequest("code", "t", "c"));
        BizException e = assertThrows(BizException.class, () -> dispatchService.dispatch(ticket.getId()));
        assertEquals(ErrorCode.SPAWN_FAILED, e.getErrorCode());
        assertEquals(TicketStatus.FAILED, ticketService.getById(ticket.getId()).getStatus());
    }

    @Test
    void testSameBotSerialAndStop() {
        Ticket first = ticketService.create(new TicketCreateRequest("sleepbot", "slow", "内容"));
        RunRecord running = dispatchService.dispatch(first.getId());
        awaitStatus(running.getId(), RunStatus.RUNNING, 3);

        // 同 bot 第二张工单应被拒绝
        Ticket second = ticketService.create(new TicketCreateRequest("sleepbot", "again", "内容"));
        BizException e = assertThrows(BizException.class, () -> dispatchService.dispatch(second.getId()));
        assertEquals(ErrorCode.BOT_RUNNING, e.getErrorCode());

        // 人工停止 → CANCELLED 联动
        RunRecord stopped = dispatchService.stop(running.getId());
        assertEquals(RunStatus.CANCELLED, stopped.getStatus());
        assertNotNull(stopped.getFinishedAt());
        assertEquals(TicketStatus.CANCELLED, ticketService.getById(first.getId()).getStatus());

        // 重复停止被拒
        BizException again = assertThrows(BizException.class, () -> dispatchService.stop(running.getId()));
        assertEquals(ErrorCode.TICKET_STATUS_CONFLICT, again.getErrorCode());

        // 释放后同 bot 可再派
        RunRecord redispatch = dispatchService.dispatch(second.getId());
        awaitTerminal(redispatch.getId(), 25);
        assertEquals(RunStatus.DONE, dispatchService.getRun(redispatch.getId()).getStatus());
    }

    @Test
    void testTimeoutMarksFailed() {
        properties.setRunTimeoutMinutes(0);
        Ticket ticket = ticketService.create(new TicketCreateRequest("sleepbot", "slow", "内容"));
        RunRecord record = dispatchService.dispatch(ticket.getId());

        RunRecord finished = awaitTerminal(record.getId(), 20);
        assertEquals(RunStatus.FAILED, finished.getStatus());
        assertTrue(finished.getNote().contains("超时"));
        assertEquals(TicketStatus.FAILED, ticketService.getById(ticket.getId()).getStatus());
    }

    @Test
    void testReadLogAndConsole() {
        Ticket ticket = ticketService.create(new TicketCreateRequest("code", "ping", "内容"));
        RunRecord record = dispatchService.dispatch(ticket.getId());
        awaitTerminal(record.getId(), 20);

        LogSlice slice = dispatchService.readLog(record.getId(), 0, 10);
        assertTrue(slice.getTotalLines() >= 3);
        // 中文输出经 UTF-8 解码应原样可读(验证 Windows GBK 平台下的读流链路)
        assertTrue(String.join("\n", slice.getLines()).contains("中文输出:你好 HermesTools"));

        String reply = dispatchService.readReply(record.getId());
        assertTrue(reply.contains("FAKE REPORT"));
    }

    @Test
    void testGetRunNotFound() {
        BizException e = assertThrows(BizException.class, () -> dispatchService.getRun("not-exist"));
        assertEquals(ErrorCode.RUN_NOT_FOUND, e.getErrorCode());
    }

    /**
     * 轮询等待运行进入终态.
     *
     * @param runId          运行主键
     * @param timeoutSeconds 最长等待秒数
     * @return 终态运行记录
     */
    private RunRecord awaitTerminal(String runId, int timeoutSeconds) {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        RunStatus status = dispatchService.getRun(runId).getStatus();
        while (!status.isFinished() && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("等待被中断", e);
            }
            status = dispatchService.getRun(runId).getStatus();
        }
        if (!status.isFinished()) {
            throw new AssertionError("运行未在 " + timeoutSeconds + " 秒内进入终态: " + status);
        }
        return dispatchService.getRun(runId);
    }

    /**
     * 轮询等待运行进入指定状态.
     *
     * @param runId          运行主键
     * @param status         期望状态
     * @param timeoutSeconds 最长等待秒数
     */
    private void awaitStatus(String runId, RunStatus status, int timeoutSeconds) {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (dispatchService.getRun(runId).getStatus() != status && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("等待被中断", e);
            }
        }
        assertEquals(status, dispatchService.getRun(runId).getStatus());
    }

    /**
     * 本机 java 可执行文件路径(子进程直调,免 cmd.exe).
     *
     * @return java 二进制路径
     */
    private String javaProcessBinary() {
        return Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();
    }

    /**
     * 测试类目录(FakeHermesMain 编译产物).
     *
     * @return 目录绝对路径
     */
    private String testClassesDir() {
        return Path.of("target", "test-classes").toAbsolutePath().normalize().toString();
    }
}
