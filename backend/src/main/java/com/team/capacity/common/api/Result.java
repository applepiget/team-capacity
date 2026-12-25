package com.team.capacity.common.api;

import lombok.Data;

import java.io.Serializable;

/**
 * 统一响应信封：{code, msg, data}，成功码固定 200。
 *
 * @param <T> 业务数据类型
 */
@Data
public class Result<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 成功码，全项目唯一取值 */
    public static final int SUCCESS_CODE = 200;

    /** 业务状态码，200 为成功 */
    private Integer code;

    /** 提示信息，失败时直接展示给用户 */
    private String msg;

    /** 业务数据，失败时为 null */
    private T data;

    public Result() {
    }

    public Result(Integer code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    /**
     * 成功响应。
     *
     * @param data 业务数据，可为 null
     * @return 信封
     */
    public static <T> Result<T> ok(T data) {
        return new Result<>(SUCCESS_CODE, "操作成功！", data);
    }

    /**
     * 无数据的成功响应。
     *
     * @return 信封
     */
    public static <T> Result<T> ok() {
        return ok(null);
    }

    /**
     * 失败响应，HTTP 状态仍为 200，由 code 表达业务失败。
     *
     * @param code 业务码
     * @param msg  提示信息
     * @return 信封
     */
    public static <T> Result<T> fail(Integer code, String msg) {
        return new Result<>(code, msg, null);
    }
}
