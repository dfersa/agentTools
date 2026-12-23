package org.ouri.hermestools.store;

import java.util.List;
import java.util.Optional;

import org.ouri.hermestools.model.domain.WebMessage;

/**
 * 网页大模型消息仓储接口.
 * <p>
 * 存储抽象:换 SQLite/MyBatis 时只换实现,service/controller 不动。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public interface WebMessageRepository {

    /**
     * 保存(新增或按 id 整体替换).
     *
     * @param webMessage 消息
     * @return 保存后的消息
     */
    WebMessage save(WebMessage webMessage);

    /**
     * 查全部(按创建时间倒序).
     *
     * @return 消息列表
     */
    List<WebMessage> findAll();

    /**
     * 按主键查询.
     *
     * @param id 主键
     * @return 消息
     */
    Optional<WebMessage> findById(String id);
}
