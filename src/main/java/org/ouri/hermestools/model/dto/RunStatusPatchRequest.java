package org.ouri.hermestools.model.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 运行状态变更请求(REST:PATCH /api/runs/{id}).
 * <p>
 * 当前仅支持取消:status 必须为 cancelled。
 *
 * @param status 目标状态
 * @author HermesTools
 * @date 2026-11-21
 */
public record RunStatusPatchRequest(
        @NotBlank(message = "status 不能为空")
        String status) {
}
