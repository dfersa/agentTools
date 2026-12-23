package org.ouri.hermestools.store;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;

import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.RunRecord;

/**
 * 派单运行记录 JSON 文件存储实现(通用基类的运行特化).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Component
public class JsonRunRepository extends AbstractJsonRepository<RunRecord> implements RunRepository {

    /** 数据文件名 */
    private static final String FILE_NAME = "runs.json";

    /**
     * 构造器.
     *
     * @param properties 应用配置
     */
    public JsonRunRepository(AppProperties properties) {
        super(properties, FILE_NAME, RunRecord::getId,
                Comparator.comparing(RunRecord::getStartedAt).reversed());
    }

    /** {@inheritDoc} */
    @Override
    protected TypeReference<List<RunRecord>> typeReference() {
        return new TypeReference<>() {
        };
    }
}
