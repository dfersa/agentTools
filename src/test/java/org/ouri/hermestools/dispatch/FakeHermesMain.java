package org.ouri.hermestools.dispatch;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 测试用假 hermes CLI(由 DispatchServiceTest 以 java 子进程方式拉起).
 * <p>
 * 约定:第一个参数为 bot 名;bot=sleepbot 时慢速执行(供超时/串行/停止用例抓窗口),
 * 其余立即写 reply.md 正常退出。stdout 显式 UTF-8(覆盖 Windows GBK 默认),验证读流解码链路。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
public final class FakeHermesMain {

    /** 慢速 bot 名(执行 15 秒) */
    private static final String SLOW_BOT = "sleepbot";

    /** 慢速执行时长(毫秒) */
    private static final long SLOW_MS = 15_000;

    /**
     * 禁止实例化.
     */
    private FakeHermesMain() {
    }

    /**
     * 程序入口.
     *
     * @param args 命令行参数(args[0]=bot 名)
     * @throws Exception 写文件/睡眠异常
     */
    public static void main(String[] args) throws Exception {
        String bot = args.length > 0 ? args[0] : "";
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.println("FAKE-HERMES started, bot=" + bot);
        out.println("中文输出:你好 HermesTools(UTF-8)");
        out.flush();
        if (SLOW_BOT.equals(bot)) {
            Thread.sleep(SLOW_MS);
        }
        Files.writeString(Path.of("reply.md"), "# FAKE REPORT" + System.lineSeparator()
                + "中文报告内容,来自 " + bot, StandardCharsets.UTF_8);
        out.println("FAKE-HERMES done");
        out.flush();
    }
}
