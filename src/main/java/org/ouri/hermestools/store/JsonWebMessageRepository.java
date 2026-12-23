package org.ouri.hermestools.store;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;

import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.WebMessage;

/**
 * 网页大模型消息 JSON 文件存储实现(通用基类的消息特化).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Component
public class JsonWebMessageRepository extends AbstractJsonRepository<WebMessage>
        implements WebMessageRepository {

    /** 数据文件名 */
    private static final String FILE_NAME = "web-messages.json";

    /**
     * 构造器.
     *
     * @param properties 应用配置
     */
    public JsonWebMessageRepository(AppProperties properties) {
        super(properties, FILE_NAME, WebMessage::getId,
                Comparator.comparing(WebMessage::getCreatedAt).reversed());
    }

    /** {@inheritDoc} */
    @Override
    protected TypeReference<List<WebMessage>> typeReference() {
        return new TypeReference<>() {
        };
    }
}
