package org.ouri.hermestools.model.vo;

/**
 * 子 bot 信息(前端舰队页用).
 *
 * @param name    bot 名称
 * @param desc    职责描述
 * @param running 是否有运行中任务(M1 恒为 false,M2 实现真实状态)
 * @author HermesTools
 * @date 2026-11-20
 */
public record BotInfo(String name, String desc, boolean running) {
}
