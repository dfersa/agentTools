package org.ouri.hermestools.dispatch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 运行控制台日志:按行落盘 + 内存环形缓冲.
 * <p>
 * 双职责:一份全量写 {workDir}/console.log(持久),一份保留最近 N 行在内存
 * (供 log 接口快速续读)。所有方法线程安全(stdout/stderr 两条读线程并发调用)。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public class ConsoleLog {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConsoleLog.class);

    /** 内存缓冲最大行数(超限裁头部) */
    private static final int BUFFER_MAX_LINES = 5000;

    /** stderr 行前缀(与 stdout 区分) */
    private static final String STDERR_PREFIX = "[stderr] ";

    private final Path logFile;
    private final Object mutex = new Object();
    private final ArrayDeque<String> buffer = new ArrayDeque<>(BUFFER_MAX_LINES);
    private long totalLines;

    /**
     * 构造器(同时创建/覆盖日志文件).
     *
     * @param logFile 日志文件路径
     */
    public ConsoleLog(Path logFile) {
        this.logFile = logFile;
        try {
            Files.createDirectories(logFile.getParent());
            Files.write(logFile, new byte[0],
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        } catch (IOException e) {
            LOGGER.error("控制台日志文件初始化失败: {}", logFile, e);
        }
    }

    /**
     * 追加一行(线程安全).
     *
     * @param stderr 是否 stderr 流
     * @param line   行内容
     */
    public void appendLine(boolean stderr, String line) {
        String normalized = stderr ? STDERR_PREFIX + line : line;
        synchronized (mutex) {
            totalLines++;
            buffer.addLast(normalized);
            while (buffer.size() > BUFFER_MAX_LINES) {
                buffer.pollFirst();
            }
            try {
                Files.writeString(logFile, normalized + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                LOGGER.error("控制台日志写入失败: {}", logFile, e);
            }
        }
    }

    /**
     * 总行数.
     *
     * @return 已接收的总行数
     */
    public long getTotalLines() {
        synchronized (mutex) {
            return totalLines;
        }
    }

    /**
     * 读取行片段(优先内存缓冲,行号超出缓冲范围时回退读文件).
     *
     * @param fromLine 起始行号(0 起)
     * @param maxLines 最大行数
     * @return 行列表
     */
    public List<String> readLines(long fromLine, int maxLines) {
        synchronized (mutex) {
            long bufferedFrom = totalLines - buffer.size();
            if (fromLine >= bufferedFrom) {
                // 命中内存缓冲
                List<String> result = new ArrayList<>();
                int skip = (int) Math.max(0, fromLine - bufferedFrom);
                int count = 0;
                for (String line : buffer) {
                    if (skip > 0) {
                        skip--;
                        continue;
                    }
                    if (count >= maxLines) {
                        break;
                    }
                    result.add(line);
                    count++;
                }
                return result;
            }
        }
        // 回退读文件(缓冲已裁掉的头部)
        return readFromFile(fromLine, maxLines);
    }

    /**
     * 从日志文件读取行片段.
     *
     * @param fromLine 起始行号(0 起)
     * @param maxLines 最大行数
     * @return 行列表
     */
    private List<String> readFromFile(long fromLine, int maxLines) {
        List<String> result = new ArrayList<>();
        if (!Files.exists(logFile)) {
            return result;
        }
        try {
            List<String> all = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            for (int i = (int) Math.min(fromLine, all.size());
                 i < all.size() && result.size() < maxLines; i++) {
                result.add(all.get(i));
            }
        } catch (IOException e) {
            LOGGER.error("控制台日志文件读取失败: {}", logFile, e);
        }
        return result;
    }
}
