package org.ouri.hermestools.store;

import java.util.List;
import java.util.Optional;

import org.ouri.hermestools.model.domain.RunRecord;

/**
 * 派单运行记录仓储接口.
 * <p>
 * 存储抽象:换 SQLite/MyBatis 时只换实现,service/controller 不动。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public interface RunRepository {

    /**
     * 保存(新增或按 id 整体替换).
     *
     * @param runRecord 运行记录
     * @return 保存后的记录
     */
    RunRecord save(RunRecord runRecord);

    /**
     * 查全部(按开始时间倒序).
     *
     * @return 运行记录列表
     */
    List<RunRecord> findAll();

    /**
     * 按主键查询.
     *
     * @param id 主键
     * @return 运行记录
     */
    Optional<RunRecord> findById(String id);
}
