package org.ouri.hermestools.service.impl;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.Ticket;
import org.ouri.hermestools.model.dto.TicketCreateRequest;
import org.ouri.hermestools.model.dto.TicketUpdateRequest;
import org.ouri.hermestools.model.enums.TicketStatus;
import org.ouri.hermestools.service.TicketService;
import org.ouri.hermestools.store.TicketRepository;

/**
 * 工单服务实现.
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@Service
public class TicketServiceImpl implements TicketService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TicketServiceImpl.class);

    private final TicketRepository ticketRepository;
    private final AppProperties properties;

    /**
     * 构造器.
     *
     * @param ticketRepository 工单仓储
     * @param properties       应用配置
     */
    public TicketServiceImpl(TicketRepository ticketRepository, AppProperties properties) {
        this.ticketRepository = ticketRepository;
        this.properties = properties;
    }

    /** {@inheritDoc} */
    @Override
    public Ticket create(TicketCreateRequest request) {
        checkBotAllowed(request.bot());
        Ticket ticket = new Ticket();
        ticket.setId(UUID.randomUUID().toString());
        ticket.setBot(request.bot().trim());
        ticket.setTitle(request.title().trim());
        ticket.setContent(request.content());
        ticket.setStatus(TicketStatus.PENDING);
        Instant now = Instant.now();
        ticket.setCreatedAt(now);
        ticket.setUpdatedAt(now);
        Ticket saved = ticketRepository.save(ticket);
        LOGGER.info("工单创建成功, id={}, bot={}", saved.getId(), saved.getBot());
        return saved;
    }

    /** {@inheritDoc} */
    @Override
    public List<Ticket> list(TicketStatus status) {
        List<Ticket> tickets = ticketRepository.findAll();
        if (status == null) {
            return tickets;
        }
        return tickets.stream()
                .filter(t -> t.getStatus() == status)
                .collect(Collectors.toList());
    }

    /** {@inheritDoc} */
    @Override
    public Ticket getById(String id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "工单不存在: " + id));
    }

    /** {@inheritDoc} */
    @Override
    public Ticket update(String id, TicketUpdateRequest request) {
        Ticket ticket = getById(id);
        if (ticket.getStatus() == TicketStatus.RUNNING) {
            throw new BizException(ErrorCode.TICKET_STATUS_CONFLICT, "运行中的工单不允许编辑");
        }
        checkBotAllowed(request.bot());
        ticket.setBot(request.bot().trim());
        ticket.setTitle(request.title().trim());
        ticket.setContent(request.content());
        ticket.setUpdatedAt(Instant.now());
        Ticket saved = ticketRepository.save(ticket);
        LOGGER.info("工单更新成功, id={}", saved.getId());
        return saved;
    }

    /** {@inheritDoc} */
    @Override
    public void delete(String id) {
        Ticket ticket = getById(id);
        if (ticket.getStatus() == TicketStatus.RUNNING) {
            throw new BizException(ErrorCode.TICKET_STATUS_CONFLICT, "运行中的工单不允许删除");
        }
        ticketRepository.deleteById(id);
        LOGGER.info("工单删除成功, id={}", id);
    }

    /** {@inheritDoc} */
    @Override
    public Ticket updateStatus(String id, TicketStatus status) {
        Ticket ticket = getById(id);
        ticket.setStatus(status);
        ticket.setUpdatedAt(Instant.now());
        Ticket saved = ticketRepository.save(ticket);
        LOGGER.info("工单状态更新, id={}, status={}", id, status);
        return saved;
    }

    /**
     * 校验 bot 在白名单内(大小写不敏感).
     *
     * @param bot bot 名称
     */
    private void checkBotAllowed(String bot) {
        boolean allowed = properties.getBots().stream()
                .anyMatch(b -> b.equalsIgnoreCase(bot));
        if (!allowed) {
            throw new BizException(ErrorCode.BOT_NOT_ALLOWED, "bot 不在白名单: " + bot);
        }
    }
}
