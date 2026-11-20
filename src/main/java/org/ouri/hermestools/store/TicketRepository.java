package org.ouri.hermestools.store;

import java.util.List;
import java.util.Optional;

import org.ouri.hermestools.model.domain.Ticket;

/**
 * 工单持久化接口(存储抽象).
 * <p>
 * M1 提供 JSON 文件实现;后续迁 SQLite/MySQL 时只替换本接口的实现类,
 * service 层与 controller 层零改动。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
public interface TicketRepository {

    /**
     * 查询全部工单(按创建时间倒序).
     *
     * @return 工单列表
     */
    List<Ticket> findAll();

    /**
     * 按主键查询.
     *
     * @param id 工单主键
     * @return 工单(不存在为空)
     */
    Optional<Ticket> findById(String id);

    /**
     * 保存(按 id upsert).
     *
     * @param ticket 工单
     * @return 保存后的工单
     */
    Ticket save(Ticket ticket);

    /**
     * 按主键删除.
     *
     * @param id 工单主键
     * @return 是否删除成功(不存在返回 false)
     */
    boolean deleteById(String id);
}
