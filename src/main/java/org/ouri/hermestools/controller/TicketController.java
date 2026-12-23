package org.ouri.hermestools.controller;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.common.result.Result;
import org.ouri.hermestools.model.domain.Ticket;
import org.ouri.hermestools.model.dto.TicketCreateRequest;
import org.ouri.hermestools.model.dto.TicketUpdateRequest;
import org.ouri.hermestools.model.enums.TicketStatus;
import org.ouri.hermestools.service.TicketService;

/**
 * 工单 REST 接口.
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    /**
     * 构造器.
     *
     * @param ticketService 工单服务
     */
    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    /**
     * 工单列表.
     *
     * @param status 状态过滤(可选:pending/running/done/failed/cancelled,大小写不敏感)
     * @return 工单列表
     */
    @GetMapping
    public Result<List<Ticket>> list(@RequestParam(value = "status", required = false) String status) {
        return Result.ok(ticketService.list(parseStatus(status)));
    }

    /**
     * 创建工单(REST:201 Created + Location 指向新资源).
     *
     * @param request 创建请求
     * @return 创建后的工单
     */
    @PostMapping
    public ResponseEntity<Result<Ticket>> create(@Valid @RequestBody TicketCreateRequest request) {
        Ticket ticket = ticketService.create(request);
        URI location = URI.create("/api/tickets/" + ticket.getId());
        return ResponseEntity.created(location).body(Result.ok(ticket));
    }

    /**
     * 工单详情.
     *
     * @param id 工单主键
     * @return 工单
     */
    @GetMapping("/{id}")
    public Result<Ticket> get(@PathVariable("id") String id) {
        return Result.ok(ticketService.getById(id));
    }

    /**
     * 更新工单.
     *
     * @param id      工单主键
     * @param request 更新请求
     * @return 更新后的工单
     */
    @PutMapping("/{id}")
    public Result<Ticket> update(@PathVariable("id") String id,
                                 @Valid @RequestBody TicketUpdateRequest request) {
        return Result.ok(ticketService.update(id, request));
    }

    /**
     * 删除工单(REST:204 No Content).
     *
     * @param id 工单主键
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") String id) {
        ticketService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * 解析状态查询参数(大小写不敏感);空值返回 null,非法值抛参数错误.
     *
     * @param status 原始参数
     * @return 状态枚举或 null
     */
    private TicketStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return TicketStatus.fromValue(status);
        } catch (IllegalArgumentException e) {
            throw new BizException(ErrorCode.PARAM_INVALID, "非法状态值: " + status);
        }
    }
}
