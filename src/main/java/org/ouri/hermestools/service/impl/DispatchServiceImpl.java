package org.ouri.hermestools.service.impl;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import jakarta.annotation.PostConstruct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.dispatch.ConsoleLog;
import org.ouri.hermestools.dispatch.ProcessRunner;
import org.ouri.hermestools.model.domain.Conversation;
import org.ouri.hermestools.model.domain.RunRecord;
import org.ouri.hermestools.model.domain.Ticket;
import org.ouri.hermestools.model.enums.ConversationStatus;
import org.ouri.hermestools.model.enums.ConversationType;
import org.ouri.hermestools.model.enums.RunStatus;
import org.ouri.hermestools.model.enums.TicketStatus;
import org.ouri.hermestools.model.vo.LogSlice;
import org.ouri.hermestools.service.ConversationService;
import org.ouri.hermestools.service.DispatchService;
import org.ouri.hermestools.service.TicketService;
import org.ouri.hermestools.store.RunRepository;

/**
 * 派单服务实现.
 * <p>
 * 状态机:工单/运行记录 RUNNING -&gt; 进程退出后按 "exit=0 且 reply.md 存在" 判
 * DONE / FAILED,人工停止 CANCELLED,超时判 FAILED。
 * 收尾统一走 finalizeRun(CAS 幂等),联动:运行记录落盘、工单状态、对话计时。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Service
public class DispatchServiceImpl implements DispatchService {

    private static final Logger LOGGER = LoggerFactory.getLogger(DispatchServiceImpl.class);

    /** runs 子目录名 */
    private static final String RUNS_DIR = "runs";

    /** 控制台日志文件名 */
    private static final String LOG_FILE_NAME = "console.log";

    /** 子 bot 报告文件名 */
    private static final String REPLY_FILE_NAME = "reply.md";

    /** 输出要求段标题 */
    private static final String OUTPUT_REQUIREMENT_HEADER =
            "---- 以下为 HermesTools 派单系统附加的输出要求(必须遵守) ----";

    /** 整理结果的最大长度(超出截断,防止 runs.json 膨胀) */
    private static final int SUMMARY_MAX_LENGTH = 20000;

    /** 无报告时从日志尾部取的行数 */
    private static final int LOG_TAIL_LINES = 50;

    /** 占位符:bot 名 */
    private static final String PLACEHOLDER_BOT = "{bot}";

    /** 占位符:任务正文 */
    private static final String PLACEHOLDER_PROMPT = "{prompt}";

    private final RunRepository runRepository;
    private final TicketService ticketService;
    private final ConversationService conversationService;
    private final ProcessRunner processRunner;
    private final AppProperties properties;

    /** 运行中的进程:runId -> 活跃运行上下文 */
    private final Map<String, LiveRun> liveRuns = new ConcurrentHashMap<>();

    /** 超时守护调度器 */
    private final ScheduledExecutorService timeoutScheduler =
            Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "run-timeout-guard");
                thread.setDaemon(true);
                return thread;
            });

    /**
     * 构造器.
     *
     * @param runRepository       运行记录仓储
     * @param ticketService       工单服务
     * @param conversationService 对话计时服务
     * @param processRunner       子进程管理器
     * @param properties          应用配置
     */
    public DispatchServiceImpl(RunRepository runRepository,
                               TicketService ticketService,
                               ConversationService conversationService,
                               ProcessRunner processRunner,
                               AppProperties properties) {
        this.runRepository = runRepository;
        this.ticketService = ticketService;
        this.conversationService = conversationService;
        this.processRunner = processRunner;
        this.properties = properties;
    }

    /**
     * 启动收尾:上次进程中断遗留的 RUNNING 记录标记为 FAILED,并联动工单与对话.
     */
    @PostConstruct
    public void reconcileStaleRunning() {
        List<RunRecord> stale = runRepository.findAll().stream()
                .filter(r -> r.getStatus() == RunStatus.RUNNING)
                .collect(Collectors.toList());
        for (RunRecord run : stale) {
            run.setStatus(RunStatus.FAILED);
            run.setFinishedAt(Instant.now());
            run.setNote("服务重启导致运行中断");
            run.setResultSummary(buildLogTail(run));
            runRepository.save(run);
            safeUpdateTicket(run.getTicketId(), TicketStatus.FAILED);
            conversationService.findOngoingByRefId(run.getId())
                    .ifPresent(conversation ->
                            conversationService.finish(conversation.getId(), ConversationStatus.FAILED));
        }
        if (!stale.isEmpty()) {
            LOGGER.warn("收尾 {} 条服务重启遗留的 RUNNING 运行记录, 已标记为 FAILED", stale.size());
        }
    }

    /** {@inheritDoc} */
    @Override
    public RunRecord dispatch(String ticketId) {
        Ticket ticket = ticketService.getById(ticketId);
        if (ticket.getStatus() == TicketStatus.RUNNING) {
            throw new BizException(ErrorCode.TICKET_STATUS_CONFLICT, "工单已有运行中的 run");
        }
        checkBotAllowed(ticket.getBot());
        ensureBotIdle(ticket.getBot());

        String runId = newRunId();
        Path workDir = buildWorkDir(runId);
        ConsoleLog consoleLog = new ConsoleLog(workDir.resolve(LOG_FILE_NAME));

        RunRecord record = new RunRecord();
        record.setId(runId);
        record.setTicketId(ticketId);
        record.setBot(ticket.getBot());
        record.setStatus(RunStatus.RUNNING);
        record.setStartedAt(Instant.now());
        record.setWorkDir(workDir.toString());
        record.setLogPath(workDir.resolve(LOG_FILE_NAME).toString());
        record.setReplyPath(workDir.resolve(REPLY_FILE_NAME).toString());
        runRepository.save(record);

        Conversation conversation = conversationService.start(
                ConversationType.SUBBOT_DISPATCH, ticket.getBot(), ticket.getTitle(), runId);

        // 工单先置 RUNNING 再起进程,避免极端快的超时守护在 dispatch 返回后回写状态造成覆盖
        ticketService.updateStatus(ticketId, TicketStatus.RUNNING);

        ProcessRunner.StartedProcess started;
        try {
            started = processRunner.start(buildCommand(ticket, workDir), workDir.toFile(), consoleLog);
        } catch (IOException e) {
            LOGGER.error("子进程拉起失败, runId={}, bot={}", runId, ticket.getBot(), e);
            runRepository.save(buildSpawnFailedRecord(record, e));
            conversationService.finish(conversation.getId(), ConversationStatus.FAILED);
            safeUpdateTicket(ticketId, TicketStatus.FAILED);
            throw new BizException(ErrorCode.SPAWN_FAILED, "子进程拉起失败: " + e.getMessage());
        }

        LiveRun live = new LiveRun(conversation.getId(), ticket.getBot(), started.process(), workDir, consoleLog);
        liveRuns.put(runId, live);
        scheduleTimeout(runId, live);
        started.exitFuture().thenAccept(process -> finalizeRun(runId, process, live));

        LOGGER.info("派单成功, runId={}, ticketId={}, bot={}, pid={}", runId, ticketId, ticket.getBot(), started.pid());
        // 返回快照:record 由收尾线程后续改写,调用方持有的是 dispatch 时刻的独立副本
        return snapshotRecord(record);
    }

    /** {@inheritDoc} */
    @Override
    public RunRecord stop(String runId) {
        RunRecord record = getRun(runId);
        if (record.getStatus().isFinished()) {
            throw new BizException(ErrorCode.TICKET_STATUS_CONFLICT, "运行已结束, 不能停止");
        }
        LiveRun live = liveRuns.get(runId);
        if (live == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "运行上下文丢失, 无法停止");
        }
        if (!live.finalized.compareAndSet(false, true)) {
            return record;
        }
        cancelTimeout(live);
        processRunner.killTree(live.pid());

        record.setStatus(RunStatus.CANCELLED);
        record.setFinishedAt(Instant.now());
        record.setResultSummary(buildLogTail(record));
        runRepository.save(record);
        safeUpdateTicket(record.getTicketId(), TicketStatus.CANCELLED);
        conversationService.finish(live.conversationId, ConversationStatus.CANCELLED);
        liveRuns.remove(runId);
        LOGGER.info("运行已停止, runId={}", runId);
        return record;
    }

    /** {@inheritDoc} */
    @Override
    public RunRecord getRun(String runId) {
        return runRepository.findById(runId)
                .orElseThrow(() -> new BizException(ErrorCode.RUN_NOT_FOUND, "运行记录不存在: " + runId));
    }

    /** {@inheritDoc} */
    @Override
    public List<RunRecord> listRuns(String ticketId, RunStatus status) {
        return runRepository.findAll().stream()
                .filter(r -> ticketId == null || ticketId.equals(r.getTicketId()))
                .filter(r -> status == null || r.getStatus() == status)
                .collect(Collectors.toList());
    }

    /** {@inheritDoc} */
    @Override
    public LogSlice readLog(String runId, long fromLine, int maxLines) {
        RunRecord record = getRun(runId);
        LiveRun live = liveRuns.get(runId);
        List<String> lines;
        long totalLines;
        if (live != null) {
            totalLines = live.consoleLog.getTotalLines();
            lines = live.consoleLog.readLines(fromLine, maxLines);
        } else {
            List<String> all = readFileLines(Path.of(record.getLogPath()));
            totalLines = all.size();
            lines = sliceLines(all, fromLine, maxLines);
        }
        LogSlice slice = new LogSlice();
        slice.setTotalLines(totalLines);
        slice.setFromLine(fromLine);
        slice.setLines(lines);
        return slice;
    }

    /** {@inheritDoc} */
    @Override
    public String readReply(String runId) {
        RunRecord record = getRun(runId);
        Path replyFile = Path.of(record.getReplyPath());
        if (!Files.exists(replyFile)) {
            throw new BizException(ErrorCode.REPLY_NOT_FOUND, "报告不存在: " + replyFile);
        }
        return String.join(System.lineSeparator(), readFileLines(replyFile));
    }

    /**
     * 进程退出后的统一收尾(幂等).
     *
     * @param runId   运行记录主键
     * @param process 已退出的进程对象
     * @param live    活跃运行上下文
     */
    private void finalizeRun(String runId, Process process, LiveRun live) {
        if (!live.finalized.compareAndSet(false, true)) {
            return;
        }
        cancelTimeout(live);
        RunRecord record = getRun(runId);
        Integer exitCode = safeExitValue(process);
        boolean replyExists = Files.exists(Path.of(record.getReplyPath()));
        RunStatus status = (exitCode != null && exitCode == 0 && replyExists) ? RunStatus.DONE : RunStatus.FAILED;

        record.setStatus(status);
        record.setExitCode(exitCode);
        record.setFinishedAt(Instant.now());
        record.setResultSummary(buildResultSummary(record, replyExists));
        if (status == RunStatus.FAILED) {
            record.setNote(replyExists ? "exitCode=" + exitCode : "exitCode=" + exitCode + " 且无 reply.md");
        }
        runRepository.save(record);
        safeUpdateTicket(record.getTicketId(), toTicketStatus(status));
        conversationService.finish(live.conversationId, toConversationStatus(status));
        liveRuns.remove(runId);
        LOGGER.info("运行收尾完成, runId={}, status={}, exitCode={}", runId, status, exitCode);
    }

    /**
     * 超时处理:强杀进程树并判 FAILED.
     *
     * @param runId 运行记录主键
     * @param live  活跃运行上下文
     */
    private void handleTimeout(String runId, LiveRun live) {
        if (!live.finalized.compareAndSet(false, true)) {
            return;
        }
        LOGGER.warn("运行超时, 强制停止, runId={}, 上限={} 分钟", runId, properties.getRunTimeoutMinutes());
        processRunner.killTree(live.pid());
        RunRecord record = getRun(runId);
        record.setStatus(RunStatus.FAILED);
        record.setFinishedAt(Instant.now());
        record.setNote("运行超时(上限 " + properties.getRunTimeoutMinutes() + " 分钟), 已强制停止");
        record.setResultSummary(buildLogTail(record));
        runRepository.save(record);
        safeUpdateTicket(record.getTicketId(), TicketStatus.FAILED);
        conversationService.finish(live.conversationId, ConversationStatus.FAILED);
        liveRuns.remove(runId);
    }

    /**
     * 注册超时守护.
     *
     * @param runId 运行记录主键
     * @param live  活跃运行上下文
     */
    private void scheduleTimeout(String runId, LiveRun live) {
        ScheduledFuture<?> future = timeoutScheduler.schedule(
                () -> handleTimeout(runId, live),
                properties.getRunTimeoutMinutes(), TimeUnit.MINUTES);
        live.timeoutFuture = future;
        LOGGER.debug("超时守护已注册, runId={}, 上限={} 分钟", runId, properties.getRunTimeoutMinutes());
    }

    /**
     * 取消超时守护.
     *
     * @param live 活跃运行上下文
     */
    private void cancelTimeout(LiveRun live) {
        ScheduledFuture<?> future = live.timeoutFuture;
        if (future != null) {
            future.cancel(false);
        }
    }

    /**
     * 构建派单命令(参数数组,模板占位符替换).
     *
     * @param ticket  工单
     * @param workDir 运行工作目录
     * @return 命令列表
     */
    private List<String> buildCommand(Ticket ticket, Path workDir) {
        String cliPath = properties.getHermesCliPath();
        if (cliPath == null || cliPath.isBlank()) {
            throw new BizException(ErrorCode.SPAWN_FAILED, "hermes.tools.hermes-cli-path 未配置");
        }
        String prompt = buildPrompt(ticket, workDir);
        List<String> tokens = Arrays.stream(properties.getHermesChatArgs().split(","))
                .map(String::trim)
                .filter(token -> !token.isEmpty())
                .collect(Collectors.toList());
        List<String> command = new ArrayList<>(tokens.size() + 1);
        command.add(cliPath.trim());
        for (String token : tokens) {
            if (PLACEHOLDER_BOT.equals(token)) {
                command.add(ticket.getBot());
            } else if (PLACEHOLDER_PROMPT.equals(token)) {
                command.add(prompt);
            } else {
                command.add(token);
            }
        }
        return command;
    }

    /**
     * 构建派单正文:工单内容 + 输出要求段(要求子 bot 把报告写到工作目录 reply.md).
     *
     * @param ticket  工单
     * @param workDir 运行工作目录
     * @return 派单正文
     */
    private String buildPrompt(Ticket ticket, Path workDir) {
        Path replyPath = workDir.resolve(REPLY_FILE_NAME);
        return ticket.getContent() + System.lineSeparator() + System.lineSeparator()
                + OUTPUT_REQUIREMENT_HEADER + System.lineSeparator()
                + "完成本工单后,必须把最终报告写入以下文件(UTF-8,Markdown):" + System.lineSeparator()
                + replyPath + System.lineSeparator()
                + "报告需自包含:结论、关键步骤、遇到的问题。未写出该文件视为任务失败。";
    }

    /**
     * 工单状态映射(枚举名一一对应).
     *
     * @param status 运行状态
     * @return 工单状态
     */
    private TicketStatus toTicketStatus(RunStatus status) {
        return TicketStatus.valueOf(status.name());
    }

    /**
     * 对话状态映射:DONE -&gt; COMPLETED,其余同名.
     *
     * @param status 运行状态
     * @return 对话状态
     */
    private ConversationStatus toConversationStatus(RunStatus status) {
        return status == RunStatus.DONE ? ConversationStatus.COMPLETED
                : ConversationStatus.valueOf(status.name());
    }

    /**
     * 整理结果:优先 reply.md 全文(超长截断),缺失时取日志尾部.
     *
     * @param record      运行记录
     * @param replyExists 报告是否存在
     * @return 整理后的结果
     */
    private String buildResultSummary(RunRecord record, boolean replyExists) {
        String summary;
        if (replyExists) {
            summary = String.join(System.lineSeparator(), readFileLines(Path.of(record.getReplyPath())));
        } else {
            summary = buildLogTail(record);
        }
        return truncate(summary, SUMMARY_MAX_LENGTH);
    }

    /**
     * 日志尾部摘要.
     *
     * @param record 运行记录
     * @return 尾部若干行
     */
    private String buildLogTail(RunRecord record) {
        List<String> all = readFileLines(Path.of(record.getLogPath()));
        int from = Math.max(0, all.size() - LOG_TAIL_LINES);
        return String.join(System.lineSeparator(), sliceLines(all, from, LOG_TAIL_LINES));
    }

    /**
     * 拉起失败时构造失败记录.
     *
     * @param record 原记录
     * @param cause  异常
     * @return 失败记录
     */
    private RunRecord buildSpawnFailedRecord(RunRecord record, IOException cause) {
        record.setStatus(RunStatus.FAILED);
        record.setFinishedAt(Instant.now());
        record.setNote("进程拉起失败: " + cause.getMessage());
        return record;
    }

    /**
     * 同 bot 串行校验:该 bot 已有运行中任务则拒绝.
     *
     * @param bot bot 名
     */
    private void ensureBotIdle(String bot) {
        boolean busy = liveRuns.values().stream().anyMatch(live -> Objects.equals(bot, live.bot));
        if (busy) {
            throw new BizException(ErrorCode.BOT_RUNNING, "该 bot 已有运行中的任务: " + bot);
        }
    }

    /**
     * bot 白名单校验(与工单创建一致,大小写不敏感).
     *
     * @param bot bot 名
     */
    private void checkBotAllowed(String bot) {
        boolean allowed = properties.getBots().stream().anyMatch(b -> b.equalsIgnoreCase(bot));
        if (!allowed) {
            throw new BizException(ErrorCode.BOT_NOT_ALLOWED, "bot 不在白名单: " + bot);
        }
    }

    /**
     * 安全更新工单状态(失败只记日志,不影响收尾主流程).
     *
     * @param ticketId 工单主键
     * @param status   目标状态
     */
    private void safeUpdateTicket(String ticketId, TicketStatus status) {
        try {
            ticketService.updateStatus(ticketId, status);
        } catch (BizException e) {
            LOGGER.warn("工单状态联动失败(工单可能已删除), ticketId={}, status={}", ticketId, status);
        }
    }

    /**
     * 安全读取退出码(进程未退出或状态异常时返回 null).
     *
     * @param process 进程对象
     * @return 退出码
     */
    private Integer safeExitValue(Process process) {
        try {
            return process.isAlive() ? null : process.exitValue();
        } catch (IllegalThreadStateException e) {
            return null;
        }
    }

    /**
     * 读取 UTF-8 文件全部行(文件不存在返回空列表).
     *
     * @param file 文件路径
     * @return 行列表
     */
    private List<String> readFileLines(Path file) {
        if (!Files.exists(file)) {
            return new ArrayList<>(0);
        }
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("文件读取失败: {}", file, e);
            return new ArrayList<>(0);
        }
    }

    /**
     * 行列表切片.
     *
     * @param lines    全部行
     * @param fromLine 起始行号(0 起)
     * @param maxLines 最大行数
     * @return 片段
     */
    private List<String> sliceLines(List<String> lines, long fromLine, int maxLines) {
        int from = (int) Math.min(Math.max(0, fromLine), lines.size());
        int to = Math.min(lines.size(), from + maxLines);
        return new ArrayList<>(lines.subList(from, to));
    }

    /**
     * 文本截断.
     *
     * @param text      原文本
     * @param maxLength 最大长度
     * @return 截断后文本
     */
    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "...(已截断)";
    }

    /**
     * 生成运行 id.
     *
     * @return UUID
     */
    private String newRunId() {
        return UUID.randomUUID().toString();
    }

    /**
     * 运行记录快照(复制字段,与收尾线程的写路径解耦).
     *
     * @param source 源记录
     * @return 独立副本
     */
    private RunRecord snapshotRecord(RunRecord source) {
        RunRecord copy = new RunRecord();
        copy.setId(source.getId());
        copy.setTicketId(source.getTicketId());
        copy.setBot(source.getBot());
        copy.setStatus(source.getStatus());
        copy.setStartedAt(source.getStartedAt());
        copy.setFinishedAt(source.getFinishedAt());
        copy.setExitCode(source.getExitCode());
        copy.setWorkDir(source.getWorkDir());
        copy.setLogPath(source.getLogPath());
        copy.setReplyPath(source.getReplyPath());
        copy.setResultSummary(source.getResultSummary());
        copy.setNote(source.getNote());
        return copy;
    }

    /**
     * 构建工作目录:data/runs/&lt;runId&gt;(绝对路径).
     *
     * @param runId 运行 id
     * @return 工作目录
     */
    private Path buildWorkDir(String runId) {
        return Path.of(properties.getDataDir()).toAbsolutePath().normalize()
                .resolve(RUNS_DIR).resolve(runId);
    }

    /**
     * 活跃运行上下文.
     */
    private static final class LiveRun {

        /** 对话计时记录 id */
        private final String conversationId;

        /** bot 名(串行校验用) */
        private final String bot;

        /** 子进程对象(退出码读取用) */
        private final Process process;

        /** 工作目录 */
        private final Path workDir;

        /** 控制台日志 */
        private final ConsoleLog consoleLog;

        /** 收尾幂等标记 */
        private final AtomicBoolean finalized = new AtomicBoolean(false);

        /** 超时守护句柄 */
        private volatile ScheduledFuture<?> timeoutFuture;

        /**
         * 构造器.
         *
         * @param conversationId 对话记录 id
         * @param bot            bot 名
         * @param process        子进程对象
         * @param workDir        工作目录
         * @param consoleLog     控制台日志
         */
        private LiveRun(String conversationId, String bot, Process process, Path workDir, ConsoleLog consoleLog) {
            this.conversationId = conversationId;
            this.bot = bot;
            this.process = process;
            this.workDir = workDir;
            this.consoleLog = consoleLog;
        }

        /**
         * 子进程 id.
         *
         * @return 进程 id
         */
        private long pid() {
            return process.pid();
        }
    }
}
