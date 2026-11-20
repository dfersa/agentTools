package org.ouri.hermestools.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.ouri.hermestools.common.result.Result;
import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.vo.BotInfo;

/**
 * 子 bot REST 接口(M1 只读).
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@RestController
@RequestMapping("/api/bots")
public class BotController {

    /** bot 职责说明(M1 静态映射) */
    private static final Map<String, String> BOT_DESCS = Map.of(
            "code", "编码+前端: Java/Vue/小程序/Android/刷题/SWE",
            "winbot", "系统/Windows/运维/远程基建");

    private final AppProperties properties;

    /**
     * 构造器.
     *
     * @param properties 应用配置
     */
    public BotController(AppProperties properties) {
        this.properties = properties;
    }

    /**
     * 子 bot 列表.
     * <p>
     * M1 阶段 running 恒为 false,M2 接入真实运行状态。
     *
     * @return bot 列表
     */
    @GetMapping
    public Result<List<BotInfo>> list() {
        List<BotInfo> bots = new ArrayList<>(properties.getBots().size());
        for (String name : properties.getBots()) {
            bots.add(new BotInfo(name, BOT_DESCS.getOrDefault(name, ""), false));
        }
        return Result.ok(bots);
    }
}
