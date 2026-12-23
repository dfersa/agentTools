package org.ouri.hermestools.store;

import java.util.List;
import java.util.Optional;

import org.ouri.hermestools.model.domain.Conversation;

/**
 * 对话记录仓储接口.
 * <p>
 * 存储抽象:换 SQLite/MyBatis 时只换实现,service/controller 不动。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public interface ConversationRepository {

    /**
     * 保存(新增或按 id 整体替换).
     *
     * @param conversation 对话记录
     * @return 保存后的记录
     */
    Conversation save(Conversation conversation);

    /**
     * 查全部(按开始时间倒序).
     *
     * @return 对话记录列表
     */
    List<Conversation> findAll();

    /**
     * 按主键查询.
     *
     * @param id 主键
     * @return 对话记录
     */
    Optional<Conversation> findById(String id);
}
