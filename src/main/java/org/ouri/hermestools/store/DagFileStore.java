package org.ouri.hermestools.store;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.dag.DagState;

/**
 * DAG 数据文件存储(dag.json 单一事实源,契约 §0/§1).
 * <p>
 * Java 引擎是唯一写入方:写盘一律"临时文件 + rename"原子覆盖;
 * 读容忍看板模式下的半截/缺失文件(契约 §0:重试一次),仍失败抛业务异常。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Component
public class DagFileStore {

    private static final Logger LOGGER = LoggerFactory.getLogger(DagFileStore.class);

    /** 契约版本号 */
    private static final int CONTRACT_VERSION = 1;

    /** 半截文件重试间隔(毫秒) */
    private static final long RETRY_DELAY_MS = 150;

    private final Path dataFile;
    private final ObjectMapper objectMapper;
    private final ReentrantLock lock = new ReentrantLock();

    /**
     * 构造器.
     *
     * @param properties 应用配置
     */
    public DagFileStore(AppProperties properties) {
        this.dataFile = Path.of(properties.getDag().getFilePath()).toAbsolutePath().normalize();
        this.objectMapper = JsonMapper.builder().build();
    }

    /**
     * 数据文件路径.
     *
     * @return 绝对路径
     */
    public Path dataFile() {
        return dataFile;
    }

    /**
     * 读全量(锁内).文件缺失抛 NOT_FOUND;损坏(半截)按契约重试一次后抛业务异常.
     *
     * @return DAG 全量状态
     */
    public DagState load() {
        lock.lock();
        try {
            return loadOnce();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 原子写盘(锁内;临时文件 + rename,契约 §0).
     *
     * @param state 全量状态
     * @return 写盘后的状态(原对象)
     */
    public DagState save(DagState state) {
        lock.lock();
        try {
            state.setVersion(CONTRACT_VERSION);
            Path tmp = dataFile.resolveSibling(dataFile.getFileName() + ".tmp");
            try {
                Files.createDirectories(dataFile.getParent());
                byte[] bytes = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(state);
                Files.write(tmp, bytes,
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
                try {
                    Files.move(tmp, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, dataFile, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                LOGGER.error("dag.json 写盘失败: {}", dataFile, e);
                throw new IllegalStateException("dag.json 写盘失败: " + dataFile, e);
            }
            return state;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 单次读取;文件不存在抛 NOT_FOUND,损坏则延后重试一次.
     *
     * @return DAG 全量状态
     */
    private DagState loadOnce() {
        if (!Files.exists(dataFile)) {
            throw new BizException(ErrorCode.NOT_FOUND,
                    "dag.json 不存在: " + dataFile + "(让主会话拆解任务生成 DAG)");
        }
        byte[] bytes = readFileQuietly();
        if (bytes == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "dag.json 读取失败: " + dataFile);
        }
        DagState state = parse(bytes);
        if (state != null) {
            return state;
        }
        // 半截文件:按契约重试一次
        LOGGER.warn("dag.json 解析失败(疑似半截文件), {}ms 后重试一次", RETRY_DELAY_MS);
        try {
            Thread.sleep(RETRY_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        bytes = readFileQuietly();
        state = bytes == null ? null : parse(bytes);
        if (state == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR,
                    "dag.json 两次读取均失败(疑似写入方异常): " + dataFile);
        }
        return state;
    }

    /**
     * 解析 dag.json 字节.
     *
     * @param bytes 文件字节
     * @return 解析结果;损坏返回 null
     */
    private DagState parse(byte[] bytes) {
        try {
            return objectMapper.readValue(bytes, new TypeReference<DagState>() {
            });
        } catch (RuntimeException e) {
            LOGGER.warn("dag.json 解析异常: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 安静读文件.
     *
     * @return 文件字节;失败返回 null
     */
    private byte[] readFileQuietly() {
        try {
            return Files.readAllBytes(dataFile);
        } catch (IOException e) {
            LOGGER.error("dag.json 读取 IO 异常: {}", dataFile, e);
            return null;
        }
    }
}
