package org.ouri.hermestools.store;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;

import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.Conversation;

/**
 * 对话记录 JSON 文件存储实现(通用基类的对话特化).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Component
public class JsonConversationRepository extends AbstractJsonRepository<Conversation>
        implements ConversationRepository {

    /** 数据文件名 */
    private static final String FILE_NAME = "conversations.json";

    /**
     * 构造器.
     *
     * @param properties 应用配置
     */
    public JsonConversationRepository(AppProperties properties) {
        super(properties, FILE_NAME, Conversation::getId,
                Comparator.comparing(Conversation::getStartedAt).reversed());
    }

    /** {@inheritDoc} */
    @Override
    protected TypeReference<List<Conversation>> typeReference() {
        return new TypeReference<>() {
        };
    }
}
