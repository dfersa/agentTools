package org.ouri.hermestools.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.Getter;
import lombok.Setter;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 应用自定义配置(前缀 hermes.tools).
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "hermes.tools")
public class AppProperties {

    /** 数据目录(相对工作目录或绝对路径),存放 tickets.json、runs/、conversations.json 等 */
    private String dataDir = "data";

    /** 允许派单的子 bot 白名单 */
    private List<String> bots = new ArrayList<>();

    /** hermes CLI 可执行文件完整路径(派单子 bot 用;建议指向 hermes.exe,避免 .cmd 依赖 cmd.exe) */
    private String hermesCliPath;

    /**
     * 派单命令参数模板,逗号分隔,{bot}/{prompt} 为占位符。
     * 注意:{prompt} 整体作为单个参数元素注入,模板里的逗号不影响含逗号的正文。
     */
    private String hermesChatArgs = "-p,{bot},chat,-q,{prompt},-Q";

    /** 单次派单最长运行时长(分钟),超时自动停止并判失败 */
    private long runTimeoutMinutes = 240;

    /** 网页端大模型渠道配置 */
    private WebLlm webLlm = new WebLlm();

    /** DAG 任务看板配置(契约 dag-contract.md v1,Java 引擎=唯一写入方) */
    private Dag dag = new Dag();

    /**
     * DAG 看板配置项.
     */
    @Getter
    @Setter
    public static class Dag {

        /** dag.json 完整路径(单一事实源,Java 原子写) */
        private String filePath = "D:/AI/agentFile/hermesFile/dag-kanban/dag.json";
    }

    /**
     * 网页端大模型渠道配置项.
     */
    @Getter
    @Setter
    public static class WebLlm {

        /** 浏览器用户数据根目录(每渠道一个子目录持久化登录态) */
        private String browserDir = "data/browser";

        /** 单次 ask 默认超时(秒) */
        private long askTimeoutSeconds = 300;

        /** 渠道开关与参数,key = 渠道 id(如 deepseek) */
        private Map<String, Channel> channels = new LinkedHashMap<>();

        /**
         * 取指定渠道参数(未配置时返回默认值,避免调用方判空).
         *
         * @param channelId 渠道 id
         * @return 渠道参数
         */
        public Channel channelProps(String channelId) {
            return channels.getOrDefault(channelId, new Channel());
        }

        /**
         * 单个网页渠道配置项.
         */
        @Getter
        @Setter
        public static class Channel {

            /** 是否启用 */
            private boolean enabled = true;

            /** 无头模式(首次登录/排障时设 false 打开可见浏览器人工登录) */
            private boolean headless = true;
        }
    }
}
