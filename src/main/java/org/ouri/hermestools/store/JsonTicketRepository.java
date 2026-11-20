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
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.domain.Ticket;

/**
 * 工单 JSON 文件存储实现.
 * <p>
 * 数据文件:{data-dir}/tickets.json。读写均走可重入锁;
 * 写入采用"临时文件 + 原子改名",防止进程中断产生半截文件损坏数据。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@Component
public class JsonTicketRepository implements TicketRepository {

    private static final Logger LOGGER = LoggerFactory.getLogger(JsonTicketRepository.class);

    /** 数据文件名 */
    private static final String FILE_NAME = "tickets.json";

    /** 临时写入文件名 */
    private static final String TMP_FILE_NAME = "tickets.json.tmp";

    private final Path dataFile;
    private final Path tmpFile;
    private final ObjectMapper objectMapper;
    private final ReentrantLock lock = new ReentrantLock();

    /**
     * 构造器.
     *
     * @param properties 应用配置
     */
    public JsonTicketRepository(AppProperties properties) {
        Path dir = Path.of(properties.getDataDir());
        this.dataFile = dir.resolve(FILE_NAME);
        this.tmpFile = dir.resolve(TMP_FILE_NAME);
        this.objectMapper = new ObjectMapper();
        // Jackson 3 内置 java.time 支持,Instant 默认 ISO-8601 输出
    }

    /** {@inheritDoc} */
    @Override
    public List<Ticket> findAll() {
        lock.lock();
        try {
            return load().stream()
                    .sorted(Comparator.comparing(Ticket::getCreatedAt).reversed())
                    .collect(Collectors.toList());
        } finally {
            lock.unlock();
        }
    }

    /** {@inheritDoc} */
    @Override
    public Optional<Ticket> findById(String id) {
        lock.lock();
        try {
            return load().stream()
                    .filter(t -> t.getId().equals(id))
                    .findFirst();
        } finally {
            lock.unlock();
        }
    }

    /** {@inheritDoc} */
    @Override
    public Ticket save(Ticket ticket) {
        lock.lock();
        try {
            List<Ticket> tickets = load();
            boolean replaced = false;
            for (int i = 0; i < tickets.size(); i++) {
                if (tickets.get(i).getId().equals(ticket.getId())) {
                    tickets.set(i, ticket);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                tickets.add(ticket);
            }
            persist(tickets);
            return ticket;
        } finally {
            lock.unlock();
        }
    }

    /** {@inheritDoc} */
    @Override
    public boolean deleteById(String id) {
        lock.lock();
        try {
            List<Ticket> tickets = load();
            boolean removed = tickets.removeIf(t -> t.getId().equals(id));
            if (removed) {
                persist(tickets);
            }
            return removed;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 从磁盘读取;文件不存在返回空列表,内容损坏记录错误日志并返回空列表(不拖垮服务).
     *
     * @return 工单列表
     */
    private List<Ticket> load() {
        if (!Files.exists(dataFile)) {
            return new ArrayList<>(0);
        }
        try {
            byte[] bytes = Files.readAllBytes(dataFile);
            if (bytes.length == 0) {
                return new ArrayList<>(0);
            }
            return objectMapper.readValue(bytes, new TypeReference<List<Ticket>>() {
            });
        } catch (IOException e) {
            LOGGER.error("工单文件读取失败,返回空列表: {}", dataFile, e);
            return new ArrayList<>(0);
        }
    }

    /**
     * 落盘(临时文件 + 原子改名;文件系统不支持原子改名时降级为普通改名).
     *
     * @param tickets 全量工单列表
     */
    private void persist(List<Ticket> tickets) {
        try {
            Files.createDirectories(dataFile.getParent());
            byte[] bytes = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(tickets);
            Files.write(tmpFile, bytes,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                Files.move(tmpFile, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmpFile, dataFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("工单文件持久化失败: {}", dataFile, e);
            throw new IllegalStateException("工单数据持久化失败", e);
        }
    }
}
