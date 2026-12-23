package org.ouri.hermestools.dispatch;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 子进程管理器.
 * <p>
 * ProcessBuilder 参数数组直传(不用 cmd /c 拼接,免引号与中文转义问题);
 * stdout/stderr 各一条 UTF-8 尾随线程;Windows 上停进程用 destroyForcibly
 * 并以 taskkill /T /F 兜底(hermes 可能带子进程树)。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Component
public class ProcessRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProcessRunner.class);

    /**
     * 启动子进程并挂上输出尾随线程.
     *
     * @param command  命令与参数列表(第一个元素为可执行文件)
     * @param workDir  工作目录
     * @param consoleLog 输出汇聚器
     * @return 已启动的进程封装
     * @throws IOException 进程拉起失败
     */
    public StartedProcess start(List<String> command, File workDir, ConsoleLog consoleLog) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workDir);
        builder.environment().put("PYTHONUTF8", "1");
        builder.environment().put("PYTHONIOENCODING", "utf-8");
        Process process = builder.start();
        LOGGER.info("子进程已启动, pid={}, command={}", process.pid(), command.get(0));

        new StreamTailer("stdout-tailer-" + process.pid(), process.getInputStream(), false, consoleLog).start();
        new StreamTailer("stderr-tailer-" + process.pid(), process.getErrorStream(), true, consoleLog).start();
        return new StartedProcess(process);
    }

    /**
     * 停止进程树.
     * <p>
     * 先 destroyForcibly,再 taskkill /T /F 兜底杀掉 hermes 带起的子进程。
     *
     * @param pid 进程 id
     */
    public void killTree(long pid) {
        ProcessHandle.of(pid).ifPresentOrElse(
                handle -> {
                    handle.destroyForcibly();
                    LOGGER.info("已发起 destroyForcibly, pid={}", pid);
                },
                () -> LOGGER.info("进程 {} 已不存在,跳过 destroyForcibly", pid));
        runTaskkill(pid);
    }

    /**
     * 调 taskkill 强杀进程树(Windows).
     *
     * @param pid 进程 id
     */
    private void runTaskkill(long pid) {
        try {
            List<String> command = List.of("taskkill", "/PID", String.valueOf(pid), "/T", "/F");
            Process taskkill = new ProcessBuilder(command).start();
            taskkill.onExit().thenRun(() -> LOGGER.info("taskkill 完成, pid={}", pid));
        } catch (IOException e) {
            LOGGER.warn("taskkill 执行失败, pid={}, 原因: {}", pid, e.getMessage());
        }
    }

    /**
     * 已启动进程封装.
     *
     * @param process 进程对象
     * @param exitFuture 进程退出 Future(完成后拿退出码)
     */
    public record StartedProcess(Process process, CompletableFuture<Process> exitFuture) {

        /**
         * 构造器(自动挂 onExit Future).
         *
         * @param process 进程对象
         */
        public StartedProcess(Process process) {
            this(process, process.onExit());
        }

        /**
         * 子进程 id.
         *
         * @return 进程 id
         */
        public long pid() {
            return process.pid();
        }
    }
}
