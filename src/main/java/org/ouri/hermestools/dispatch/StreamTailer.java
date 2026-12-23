package org.ouri.hermestools.dispatch;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 进程输出流尾随线程.
 * <p>
 * 按行读取一个输入流(stdout 或 stderr),UTF-8 解码(Windows 平台默认 GBK,必须显式指定),
 * 逐行交给 ConsoleLog。一行一事件,不按 chunk 推半行。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public class StreamTailer extends Thread {

    private static final Logger LOGGER = LoggerFactory.getLogger(StreamTailer.class);

    private final InputStream input;
    private final boolean stderr;
    private final ConsoleLog consoleLog;

    /**
     * 构造器.
     *
     * @param name       线程名
     * @param input      输入流
     * @param stderr     是否 stderr
     * @param consoleLog 日志汇聚器
     */
    public StreamTailer(String name, InputStream input, boolean stderr, ConsoleLog consoleLog) {
        super(name);
        this.input = input;
        this.stderr = stderr;
        this.consoleLog = consoleLog;
        setDaemon(true);
    }

    /** {@inheritDoc} */
    @Override
    public void run() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                consoleLog.appendLine(stderr, line);
            }
        } catch (IOException e) {
            // 进程被 kill 时流会中断,属正常路径
            LOGGER.debug("输出流读取结束({}): {}", getName(), e.getMessage());
        }
    }
}
