package org.ouri.hermestools.service;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.Ticket;
import org.ouri.hermestools.model.dto.TicketCreateRequest;
import org.ouri.hermestools.model.dto.TicketUpdateRequest;
import org.ouri.hermestools.model.enums.TicketStatus;
import org.ouri.hermestools.service.impl.TicketServiceImpl;
import org.ouri.hermestools.store.JsonTicketRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工单服务单元测试(M1 验收标准).
 *
 * @author HermesTools
 * @date 2026-11-20
 */
class TicketServiceTest {

    /** 每个用例独立的临时数据目录 */
    @TempDir
    Path tempDir;

    private TicketService ticketService;

    /**
     * 每个用例前重建服务实例(隔离数据).
     */
    @BeforeEach
    void setUp() {
        ticketService = newService();
    }

    /**
     * 新建指向临时目录的服务实例.
     *
     * @return 服务实例
     */
    private TicketService newService() {
        AppProperties properties = new AppProperties();
        properties.setDataDir(tempDir.toString());
        properties.setBots(List.of("code", "winbot"));
        return new TicketServiceImpl(new JsonTicketRepository(properties), properties);
    }

    @Test
    void testCreateAndList() {
        Ticket ticket = ticketService.create(new TicketCreateRequest("code", "ping", "回复 OK 两个字母"));
        assertEquals(TicketStatus.PENDING, ticket.getStatus());
        assertEquals("code", ticket.getBot());
        assertEquals(1, ticketService.list(null).size());
        assertEquals(1, ticketService.list(TicketStatus.PENDING).size());
        assertEquals(0, ticketService.list(TicketStatus.RUNNING).size());
    }

    @Test
    void testCreateRejectsUnknownBot() {
        BizException e = assertThrows(BizException.class,
                () -> ticketService.create(new TicketCreateRequest("hacker", "t", "c")));
        assertEquals(ErrorCode.BOT_NOT_ALLOWED, e.getErrorCode());
    }

    @Test
    void testUpdateAndDelete() {
        Ticket ticket = ticketService.create(new TicketCreateRequest("winbot", "t1", "c1"));
        Ticket updated = ticketService.update(ticket.getId(), new TicketUpdateRequest("winbot", "t2", "c2"));
        assertEquals("t2", updated.getTitle());
        assertEquals(TicketStatus.PENDING, updated.getStatus());
        ticketService.delete(ticket.getId());
        assertTrue(ticketService.list(null).isEmpty());
    }

    @Test
    void testGetByIdNotFound() {
        BizException e = assertThrows(BizException.class, () -> ticketService.getById("not-exist"));
        assertEquals(ErrorCode.NOT_FOUND, e.getErrorCode());
    }

    @Test
    void testPersistenceAcrossRestart() {
        Ticket ticket = ticketService.create(new TicketCreateRequest("code", "t", "c"));
        // 模拟重启:同目录新建仓储与服务,数据应仍在
        TicketService restarted = newService();
        assertEquals(1, restarted.list(null).size());
        assertEquals(ticket.getId(), restarted.list(null).get(0).getId());
    }
}
