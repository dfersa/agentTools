package org.ouri.hermestools.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.ouri.hermestools.common.constant.TicketConstants;

/**
 * 网页大模型消息发送请求.
 *
 * @param content 消息内容
 * @author HermesTools
 * @date 2026-11-21
 */
public record WebMessageSendRequest(
        @NotBlank(message = "content 不能为空")
        @Size(max = TicketConstants.MAX_CONTENT_LENGTH, message = "内容超过 20000 字符")
        String content) {
}
