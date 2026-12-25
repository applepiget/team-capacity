package com.team.capacity.common.exception;

import cn.hutool.core.util.IdUtil;
import com.alibaba.excel.exception.ExcelAnalysisException;
import com.alibaba.excel.exception.ExcelCommonException;
import com.team.capacity.common.api.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import java.util.Set;

/**
 * 全局异常处理：业务异常转业务码，未知异常转 5001 并带 traceId。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 业务异常：按异常自身携带的码返回。
     *
     * @param e 业务异常
     * @return 失败信封
     */
    @ExceptionHandler(BizException.class)
    public Result<Void> handleBizException(BizException e) {
        log.warn("业务异常，code={}, msg={}", e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    /**
     * 请求体字段校验失败（@Valid + @RequestBody）。
     *
     * @param e 校验异常
     * @return 1001 信封，msg 指明字段
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        return Result.fail(ErrorCode.PARAM_INVALID.getCode(), buildFieldMessage(e.getBindingResult().getFieldError()));
    }

    /**
     * 表单绑定校验失败。
     *
     * @param e 绑定异常
     * @return 1001 信封
     */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBindException(BindException e) {
        return Result.fail(ErrorCode.PARAM_INVALID.getCode(), buildFieldMessage(e.getBindingResult().getFieldError()));
    }

    /**
     * 方法参数约束校验失败。
     *
     * @param e 约束异常
     * @return 1001 信封
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraintViolation(ConstraintViolationException e) {
        Set<ConstraintViolation<?>> violations = e.getConstraintViolations();
        String detail = violations.isEmpty() ? ErrorCode.PARAM_INVALID.getMsg() : violations.iterator().next().getMessage();
        return Result.fail(ErrorCode.PARAM_INVALID.getCode(), "参数不合法：" + detail);
    }

    /**
     * 请求体缺失或 JSON 格式错误。
     *
     * @param e 解析异常
     * @return 1001 信封
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleMessageNotReadable(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败：{}", e.getMessage());
        return Result.fail(ErrorCode.PARAM_INVALID.getCode(), "请求体格式不正确");
    }

    /**
     * 唯一键冲突：以数据库唯一索引作为并发写入的最终防线。
     *
     * @param e 唯一键异常
     * @return 1004 信封
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicateKey(DuplicateKeyException e) {
        log.warn("唯一键冲突：{}", e.getMessage());
        return Result.fail(ErrorCode.DUPLICATE.getCode(), "数据已存在，请勿重复提交");
    }

    /**
     * 上传文件超过 multipart 限制。
     *
     * <p>这个异常由 Spring 在进入 Controller 之前抛出，若不单独处理会落到兜底分支，
     * 返回「系统繁忙」——用户实际只是传了个大文件，提示完全对不上。
     * 另外它抛出时 multipart 解析已经失败，Controller 里的文件级校验根本没机会执行。</p>
     *
     * @param e 超限异常
     * @return 2007 信封
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleMaxUploadSize(MaxUploadSizeExceededException e) {
        log.warn("上传文件超过大小限制：{}", e.getMessage());
        return Result.fail(ErrorCode.FILE_INVALID.getCode(), "文件超过 5MB，请拆分后重新上传");
    }

    /**
     * Excel 解析异常兜底（easyexcel 3.0.5 的读侧异常）。
     *
     * <p>正常路径由 M-06 的解析器自己捕获并给出「请用模板另存为 .xlsx」这类可操作提示；
     * 这里只兜住解析器没包到的位置，避免传一个坏文件得到「系统繁忙」。</p>
     *
     * @param e 解析异常
     * @return 2007 信封
     */
    @ExceptionHandler({ExcelCommonException.class, ExcelAnalysisException.class})
    public Result<Void> handleExcelException(RuntimeException e) {
        log.warn("Excel 解析失败：{}", e.getMessage());
        return Result.fail(ErrorCode.FILE_INVALID.getCode(), "文件无法解析，请用模板另存为 .xlsx 后重试");
    }

    /**
     * 兜底异常：不外泄堆栈与 SQL，返回 traceId 便于排障。
     *
     * @param e 未知异常
     * @return 5001 信封
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        String traceId = IdUtil.fastSimpleUUID().substring(0, 8);
        log.error("系统异常，traceId={}", traceId, e);
        return Result.fail(ErrorCode.SYSTEM_ERROR.getCode(), "系统繁忙，请稍后重试（traceId：" + traceId + "）");
    }

    private String buildFieldMessage(FieldError fieldError) {
        if (fieldError == null) {
            return ErrorCode.PARAM_INVALID.getMsg();
        }
        return "参数不合法：" + fieldError.getDefaultMessage();
    }
}
