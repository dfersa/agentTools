package org.ouri.hermestools.config;

import java.util.ArrayList;
import java.util.List;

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

    /** 数据目录(相对工作目录或绝对路径),存放 tickets.json 与 runs/ */
    private String dataDir = "data";

    /** 允许派单的子 bot 白名单 */
    private List<String> bots = new ArrayList<>();
}
