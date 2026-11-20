package org.ouri.hermestools.common.result;

import lombok.Getter;
import lombok.Setter;

import org.ouri.hermestools.common.exception.ErrorCode;

/**
 * 统一 API 响应包装.
 * <p>
 * 所有 REST 接口一律返回该结构:code=0 表示成功,非 0 表示失败,msg 为可读信息。
 *
 * @param <T> 数据类型
 * @author HermesTools
 * @date 2026-11-20
 */
@Getter
@Setter
public class Result<T> {

    /** 错误码,0 = 成功 */
    private int code;

    /** 可读信息 */
    private String msg;

    /** 业务数据 */
    private T data;

    /**
     * 无参构造(Jackson 反序列化用).
     */
    public Result() {
    }

    /**
     * 全参构造.
     *
     * @param code 错误码
     * @param msg  信息
     * @param data 数据
     */
    public Result(int code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    /**
     * 成功响应(带数据).
     *
     * @param data 数据
     * @param <T>  数据类型
     * @return 响应
     */
    public static <T> Result<T> ok(T data) {
        return new Result<>(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMessage(), data);
    }

    /**
     * 成功响应(无数据).
     *
     * @param <T> 数据类型
     * @return 响应
     */
    public static <T> Result<T> ok() {
        return ok(null);
    }

    /**
     * 失败响应(使用错误码默认信息).
     *
     * @param errorCode 错误码
     * @param <T>       数据类型
     * @return 响应
     */
    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    /**
     * 失败响应(自定义信息).
     *
     * @param errorCode 错误码
     * @param msg       自定义信息
     * @param <T>       数据类型
     * @return 响应
     */
    public static <T> Result<T> fail(ErrorCode errorCode, String msg) {
        return new Result<>(errorCode.getCode(), msg, null);
    }
}
