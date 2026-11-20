package org.ouri.hermestools.common.exception;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import org.ouri.hermestools.common.result.Result;

/**
 * 全局异常处理器.
 * <p>
 * 统一把未捕获异常转换为 {@link Result} 返回,保证前端永远拿到统一结构,异常不裸奔。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常.
     *
     * @param e 业务异常
     * @return 统一响应
     */
    @ExceptionHandler(BizException.class)
    public Result<Void> handleBizException(BizException e) {
        LOGGER.warn("业务异常: code={}, msg={}", e.getErrorCode().getCode(), e.getMessage());
        return Result.fail(e.getErrorCode(), e.getMessage());
    }

    /**
     * 参数校验异常(Bean Validation 失败).
     *
     * @param e 校验异常
     * @return 统一响应(携带具体字段错误)
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidException(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        LOGGER.warn("参数校验失败: {}", msg);
        return Result.fail(ErrorCode.PARAM_INVALID, msg);
    }

    /**
     * 路由/静态资源不存在.
     *
     * @param e Spring 6.1+ 的 404 异常
     * @return 统一响应
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public Result<Void> handleNotFound(NoResourceFoundException e) {
        LOGGER.info("请求路径不存在: {}", e.getResourcePath());
        return Result.fail(ErrorCode.NOT_FOUND);
    }

    /**
     * 兜底:其余未捕获异常.
     *
     * @param e 异常
     * @return 统一响应(内部错误,详情只进日志)
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        LOGGER.error("未捕获异常", e);
        return Result.fail(ErrorCode.INTERNAL_ERROR);
    }
}
