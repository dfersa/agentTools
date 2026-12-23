package org.ouri.hermestools.service;

import java.util.List;

import org.ouri.hermestools.model.domain.Ticket;
import org.ouri.hermestools.model.dto.TicketCreateRequest;
import org.ouri.hermestools.model.dto.TicketUpdateRequest;
import org.ouri.hermestools.model.enums.TicketStatus;

/**
 * 工单服务接口.
 *
 * @author HermesTools
 * @date 2026-11-20
 */
public interface TicketService {

    /**
     * 创建工单(状态初始为 PENDING).
     *
     * @param request 创建请求
     * @return 创建后的工单
     * @throws org.ouri.hermestools.common.exception.BizException bot 不在白名单
     */
    Ticket create(TicketCreateRequest request);

    /**
     * 查询工单列表(按创建时间倒序).
     *
     * @param status 状态过滤,为 null 表示全部
     * @return 工单列表
     */
    List<Ticket> list(TicketStatus status);

    /**
     * 按 id 查询工单.
     *
     * @param id 工单主键
     * @return 工单
     * @throws org.ouri.hermestools.common.exception.BizException 不存在时抛 NOT_FOUND
     */
    Ticket getById(String id);

    /**
     * 更新工单.
     *
     * @param id      工单主键
     * @param request 更新请求
     * @return 更新后的工单
     * @throws org.ouri.hermestools.common.exception.BizException RUNNING 状态禁止编辑
     */
    Ticket update(String id, TicketUpdateRequest request);

    /**
     * 删除工单.
     *
     * @param id 工单主键
     * @throws org.ouri.hermestools.common.exception.BizException RUNNING 状态禁止删除
     */
    void delete(String id);

    /**
     * 更新工单状态(内部联动:派单运行结束由 DispatchService 调用).
     *
     * @param id     工单主键
     * @param status 目标状态
     * @return 更新后的工单
     */
    Ticket updateStatus(String id, TicketStatus status);
}
