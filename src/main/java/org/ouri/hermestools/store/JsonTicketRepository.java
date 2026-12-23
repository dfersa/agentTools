package org.ouri.hermestools.store;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;

import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.Ticket;

/**
 * 工单 JSON 文件存储实现(通用基类的工单特化).
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@Component
public class JsonTicketRepository extends AbstractJsonRepository<Ticket> implements TicketRepository {

    /** 数据文件名 */
    private static final String FILE_NAME = "tickets.json";

    /**
     * 构造器.
     *
     * @param properties 应用配置
     */
    public JsonTicketRepository(AppProperties properties) {
        super(properties, FILE_NAME, Ticket::getId,
                Comparator.comparing(Ticket::getCreatedAt).reversed());
    }

    /** {@inheritDoc} */
    @Override
    protected TypeReference<List<Ticket>> typeReference() {
        return new TypeReference<>() {
        };
    }
}
