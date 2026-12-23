package org.ouri.hermestools.common.exception;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import org.ouri.hermestools.common.result.Result;

/**
 * 全局异常处理器.
 * <p>
 * REST 风格:HTTP 状态码反映真实结果(400/404/409/500),响应体保持统一
 * {@link Result} 结构(code 辅助客户端精确定位)。状态码取自 {@link ErrorCode#getHttpStatus()}。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常:按错误码自带的 HTTP 状态返回.
     *
     * @param e 业务异常
     * @return 统一响应
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> handleBizException(BizException e) {
        LOGGER.warn("业务异常: code={}, msg={}", e.getErrorCode().getCode(), e.getMessage());
        return build(e.getErrorCode(), e.getMessage());
    }

    /**
     * 参数校验异常(Bean Validation 失败).
     *
     * @param e 校验异常
     * @return 统一响应(携带具体字段错误)
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleValidException(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        LOGGER.warn("参数校验失败: {}", msg);
        return build(ErrorCode.PARAM_INVALID, msg);
    }

    /**
     * 路由/静态资源不存在.
     *
     * @param e Spring 6.1+ 的 404 异常
     * @return 统一响应
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNotFound(NoResourceFoundException e) {
        LOGGER.info("请求路径不存在: {}", e.getResourcePath());
        return build(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.getMessage());
    }

    /**
     * 兜底:其余未捕获异常.
     *
     * @param e 异常
     * @return 统一响应(内部错误,详情只进日志)
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e) {
        LOGGER.error("未捕获异常", e);
        return build(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getMessage());
    }

    /**
     * 构建带 HTTP 状态的统一失败响应.
     *
     * @param errorCode 错误码
     * @param msg       错误信息
     * @return 响应
     */
    private ResponseEntity<Result<Void>> build(ErrorCode errorCode, String msg) {
        return ResponseEntity.status(errorCode.getHttpStatus()).body(Result.fail(errorCode, msg));
    }
}
