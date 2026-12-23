package org.ouri.hermestools.store;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import org.ouri.hermestools.config.AppProperties;

/**
 * JSON 文件仓储通用基类.
 * <p>
 * 数据文件:{data-dir}/{fileName}。读写均走可重入锁;
 * 写入采用"临时文件 + 原子改名",防止进程中断产生半截文件损坏数据。
 * 文件不存在返回空列表;内容损坏记错误日志并返回空列表(不拖垮服务)。
 * 子类只需提供文件名、id 提取器、排序器与 Jackson 类型引用。
 *
 * @param <T> 实体类型
 * @author HermesTools
 * @date 2026-11-21
 */
public abstract class AbstractJsonRepository<T> {

    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractJsonRepository.class);

    /** 临时写入文件后缀 */
    private static final String TMP_SUFFIX = ".tmp";

    private final Path dataFile;
    private final Path tmpFile;
    private final ObjectMapper objectMapper;
    private final Function<T, String> idExtractor;
    private final Comparator<T> sortOrder;
    private final ReentrantLock lock = new ReentrantLock();

    /**
     * 构造器.
     *
     * @param properties  应用配置(取数据目录)
     * @param fileName    数据文件名
     * @param idExtractor 实体 id 提取器
     * @param sortOrder   findAll 的排序规则
     */
    protected AbstractJsonRepository(AppProperties properties, String fileName,
                                     Function<T, String> idExtractor, Comparator<T> sortOrder) {
        Path dir = Path.of(properties.getDataDir());
        this.dataFile = dir.resolve(fileName);
        this.tmpFile = dir.resolve(fileName + TMP_SUFFIX);
        this.objectMapper = new ObjectMapper();
        this.idExtractor = idExtractor;
        this.sortOrder = sortOrder;
        // Jackson 3 内置 java.time 支持,Instant 默认 ISO-8601 输出
    }

    /**
     * 子类提供 Jackson 类型引用(泛型擦除,必须由具体子类给出).
     *
     * @return 列表类型引用
     */
    protected abstract TypeReference<List<T>> typeReference();

    /**
     * 查全部(按构造时给定的排序).
     *
     * @return 实体列表
     */
    public List<T> findAll() {
        lock.lock();
        try {
            return load().stream().sorted(sortOrder).collect(Collectors.toList());
        } finally {
            lock.unlock();
        }
    }

    /**
     * 按主键查询.
     *
     * @param id 主键
     * @return 实体
     */
    public Optional<T> findById(String id) {
        lock.lock();
        try {
            return load().stream()
                    .filter(entity -> idExtractor.apply(entity).equals(id))
                    .findFirst();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 保存(新增或按 id 整体替换).
     *
     * @param entity 实体
     * @return 保存后的实体
     */
    public T save(T entity) {
        lock.lock();
        try {
            List<T> entities = load();
            String id = idExtractor.apply(entity);
            boolean replaced = false;
            for (int i = 0; i < entities.size(); i++) {
                if (idExtractor.apply(entities.get(i)).equals(id)) {
                    entities.set(i, entity);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                entities.add(entity);
            }
            persist(entities);
            return entity;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 按主键删除.
     *
     * @param id 主键
     * @return 是否删除了记录
     */
    public boolean deleteById(String id) {
        lock.lock();
        try {
            List<T> entities = load();
            boolean removed = entities.removeIf(entity -> idExtractor.apply(entity).equals(id));
            if (removed) {
                persist(entities);
            }
            return removed;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 从磁盘读取.
     *
     * @return 实体列表
     */
    private List<T> load() {
        if (!Files.exists(dataFile)) {
            return new ArrayList<>(0);
        }
        try {
            byte[] bytes = Files.readAllBytes(dataFile);
            if (bytes.length == 0) {
                return new ArrayList<>(0);
            }
            return objectMapper.readValue(bytes, typeReference());
        } catch (IOException e) {
            LOGGER.error("数据文件读取失败,返回空列表: {}", dataFile, e);
            return new ArrayList<>(0);
        }
    }

    /**
     * 落盘(临时文件 + 原子改名;文件系统不支持原子改名时降级为普通改名).
     *
     * @param entities 全量实体列表
     */
    private void persist(List<T> entities) {
        try {
            Files.createDirectories(dataFile.getParent());
            byte[] bytes = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(entities);
            Files.write(tmpFile, bytes,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                Files.move(tmpFile, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmpFile, dataFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("数据文件持久化失败: {}", dataFile, e);
            throw new IllegalStateException("数据持久化失败: " + dataFile, e);
        }
    }
}
