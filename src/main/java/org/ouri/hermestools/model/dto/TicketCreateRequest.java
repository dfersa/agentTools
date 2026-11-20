package org.ouri.hermestools.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.ouri.hermestools.common.constant.TicketConstants;

/**
 * 工单创建请求.
 *
 * @param bot     目标 bot
 * @param title   标题
 * @param content 正文
 * @author HermesTools
 * @date 2026-11-20
 */
public record TicketCreateRequest(
        @NotBlank(message = "bot 不能为空")
        @Size(max = TicketConstants.MAX_BOT_LENGTH, message = "bot 名称过长")
        String bot,
        @NotBlank(message = "标题不能为空")
        @Size(max = TicketConstants.MAX_TITLE_LENGTH, message = "标题超过 100 字符")
        String title,
        @NotBlank(message = "正文不能为空")
        @Size(max = TicketConstants.MAX_CONTENT_LENGTH, message = "正文超过 20000 字符")
        String content) {
}
