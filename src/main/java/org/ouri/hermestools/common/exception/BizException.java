package org.ouri.hermestools.common.exception;

/**
 * 业务异常(运行时异常).
 * <p>
 * 业务校验失败时抛出,由 {@link GlobalExceptionHandler} 统一转换为 {@code Result} 响应。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode errorCode;

    /**
     * 使用错误码默认信息构造.
     *
     * @param errorCode 错误码
     */
    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    /**
     * 使用自定义信息构造(错误码不变).
     *
     * @param errorCode 错误码
     * @param message   自定义错误信息
     */
    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * 获取错误码.
     *
     * @return 错误码
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
