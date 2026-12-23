package org.ouri.hermestools.model.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 运行创建请求(REST:POST /api/runs).
 *
 * @param ticketId 目标工单主键
 * @author HermesTools
 * @date 2026-11-21
 */
public record RunCreateRequest(
        @NotBlank(message = "ticketId 不能为空")
        String ticketId) {
}
