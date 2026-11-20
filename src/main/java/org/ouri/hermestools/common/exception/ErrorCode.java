package org.ouri.hermestools.common.exception;

/**
 * 业务错误码枚举.
 * <p>
 * 编码约定:0 = 成功;4xxxx = 客户端/业务错误;404xx = 资源不存在;5xxxx = 服务端错误。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
public enum ErrorCode {

    /** 操作成功 */
    SUCCESS(0, "操作成功"),
    /** 参数错误 */
    PARAM_INVALID(40000, "参数错误"),
    /** bot 不在白名单 */
    BOT_NOT_ALLOWED(40001, "bot 不在白名单"),
    /** 工单状态不允许该操作 */
    TICKET_STATUS_CONFLICT(40002, "工单当前状态不允许该操作"),
    /** 该 bot 已有运行中的任务(M2 启用) */
    BOT_RUNNING(40003, "该 bot 已有运行中的任务"),
    /** 资源不存在 */
    NOT_FOUND(40400, "资源不存在"),
    /** 报告不存在(M3 启用) */
    REPLY_NOT_FOUND(40401, "报告不存在"),
    /** 服务器内部错误 */
    INTERNAL_ERROR(50000, "服务器内部错误"),
    /** 进程拉起失败(M2 启用) */
    SPAWN_FAILED(50001, "进程拉起失败");

    private final int code;
    private final String message;

    /**
     * 构造错误码.
     *
     * @param code    错误码
     * @param message 默认错误信息
     */
    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 获取错误码数值.
     *
     * @return 错误码数值
     */
    public int getCode() {
        return code;
    }

    /**
     * 获取默认错误信息.
     *
     * @return 默认错误信息
     */
    public String getMessage() {
        return message;
    }
}
