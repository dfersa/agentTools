package org.ouri.hermestools.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 业务错误码枚举.
 * <p>
 * 编码约定:0 = 成功;4xxxx = 客户端/业务错误;404xx = 资源不存在;5xxxx = 服务端错误。
 * 每个错误码自带对应的 HTTP 状态码(REST:状态码反映真实结果,业务码辅助定位)。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
public enum ErrorCode {

    /** 操作成功 */
    SUCCESS(0, "操作成功", HttpStatus.OK),
    /** 参数错误 */
    PARAM_INVALID(40000, "参数错误", HttpStatus.BAD_REQUEST),
    /** bot 不在白名单 */
    BOT_NOT_ALLOWED(40001, "bot 不在白名单", HttpStatus.BAD_REQUEST),
    /** 工单状态不允许该操作 */
    TICKET_STATUS_CONFLICT(40002, "工单当前状态不允许该操作", HttpStatus.CONFLICT),
    /** 该 bot 已有运行中的任务 */
    BOT_RUNNING(40003, "该 bot 已有运行中的任务", HttpStatus.CONFLICT),
    /** 渠道未就绪(未实现/未启用) */
    CHANNEL_NOT_READY(40004, "渠道未就绪", HttpStatus.BAD_REQUEST),
    /** 该渠道已有未完成的消息 */
    CHANNEL_BUSY(40005, "该渠道已有未完成的消息", HttpStatus.CONFLICT),
    /** 渠道未登录或登录态失效 */
    LOGIN_REQUIRED(40006, "渠道未登录或登录态失效", HttpStatus.CONFLICT),
    /** 资源不存在 */
    NOT_FOUND(40400, "资源不存在", HttpStatus.NOT_FOUND),
    /** 报告不存在 */
    REPLY_NOT_FOUND(40401, "报告不存在", HttpStatus.NOT_FOUND),
    /** 运行记录不存在 */
    RUN_NOT_FOUND(40402, "运行记录不存在", HttpStatus.NOT_FOUND),
    /** 渠道不存在 */
    CHANNEL_NOT_FOUND(40403, "渠道不存在", HttpStatus.NOT_FOUND),
    /** 服务器内部错误 */
    INTERNAL_ERROR(50000, "服务器内部错误", HttpStatus.INTERNAL_SERVER_ERROR),
    /** 进程拉起失败 */
    SPAWN_FAILED(50001, "进程拉起失败", HttpStatus.INTERNAL_SERVER_ERROR),
    /** 消息发送/等待回复失败 */
    SEND_FAILED(50002, "消息发送失败", HttpStatus.INTERNAL_SERVER_ERROR);

    private final int code;
    private final String message;
    private final HttpStatus httpStatus;

    /**
     * 构造错误码.
     *
     * @param code       错误码
     * @param message    默认错误信息
     * @param httpStatus 对应 HTTP 状态码
     */
    ErrorCode(int code, String message, HttpStatus httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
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

    /**
     * 获取对应 HTTP 状态码.
     *
     * @return HTTP 状态码
     */
    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
