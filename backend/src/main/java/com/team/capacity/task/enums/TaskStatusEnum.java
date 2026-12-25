package com.team.capacity.task.enums;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;

/**
 * 任务状态。码值落库且对外输出，一经上线禁止重排。
 */
public enum TaskStatusEnum {

    /** 待开始：新建后的默认状态 */
    PENDING(10, "待开始", false, true),

    /** 开发中 */
    DEVELOPING(20, "开发中", false, true),

    /** 功能测试中 */
    TESTING(30, "功能测试中", false, true),

    /** 已交付正式版 */
    DELIVERED(40, "已交付正式版", false, true),

    /** 投产完成：默认移出已排期，是否计入由 M-04 开关决定 */
    LIVE(50, "投产完成", false, false),

    /** 已关闭：终态 */
    CLOSED(60, "已关闭", true, false),

    /** 已暂停：挂起，prev_status 记录来源 */
    PAUSED(70, "已暂停", false, false),

    /** 已取消：终态 */
    CANCELLED(80, "已取消", true, false);

    private final Integer code;

    private final String desc;

    /** 终态不可再迁移 */
    private final boolean terminal;

    /** 是否默认计入已排期（产能口径的唯一依据，M-03 直接读该标记） */
    private final boolean scheduled;

    TaskStatusEnum(Integer code, String desc, boolean terminal, boolean scheduled) {
        this.code = code;
        this.desc = desc;
        this.terminal = terminal;
        this.scheduled = scheduled;
    }

    public Integer getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public boolean isTerminal() {
        return terminal;
    }

    public boolean isScheduled() {
        return scheduled;
    }

    /**
     * 码值转文案，未知值返回空串而非抛异常，供展示兜底。
     *
     * <p>与 {@link #fromValue} 的分工：{@code fromValue} 用于<b>入参校验</b>（非法值必须报 1001），
     * 本方法用于<b>出参展示</b>（历史脏数据不该让整个列表 500）。</p>
     *
     * @param code 状态码
     * @return 文案，未知码返回空串
     */
    public static String descOf(Integer code) {
        for (TaskStatusEnum status : values()) {
            if (status.code.equals(code)) {
                return status.desc;
            }
        }
        return "";
    }

    /**
     * 按码值解析状态。
     *
     * @param code 状态码
     * @return 状态枚举
     */
    public static TaskStatusEnum fromValue(Integer code) {
        for (TaskStatusEnum status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        throw new BizException(ErrorCode.PARAM_INVALID, "任务状态不合法：" + code);
    }
}
