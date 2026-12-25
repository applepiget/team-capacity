package com.team.capacity.task.enums;

import cn.hutool.core.util.StrUtil;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;

/**
 * 任务状态流转事件。共 9 个，与 8 个状态构成 72 种组合，其中仅 17 种合法。
 */
public enum TaskEventEnum {

    /** 开始开发 */
    START("开始开发"),

    /** 提交功能测试 */
    SUBMIT_TEST("提交功能测试"),

    /** 交付正式版 */
    DELIVER_RELEASE("交付正式版"),

    /** 投产上线 */
    GO_LIVE("投产上线"),

    /** 关闭任务 */
    CLOSE("关闭任务"),

    /** 暂停 */
    PAUSE("暂停"),

    /** 恢复（回到暂停前状态） */
    RESUME("恢复"),

    /** 取消 */
    CANCEL("取消"),

    /** 回退（纠错，仅相邻状态） */
    ROLLBACK("回退");

    private final String desc;

    TaskEventEnum(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 按名称解析事件，非法值抛 1001。
     *
     * @param name 事件名（大写）
     * @return 事件枚举
     */
    public static TaskEventEnum fromName(String name) {
        String normalized = StrUtil.trim(name);
        for (TaskEventEnum event : values()) {
            if (event.name().equalsIgnoreCase(normalized)) {
                return event;
            }
        }
        throw new BizException(ErrorCode.PARAM_INVALID, "流转事件不合法：" + name);
    }
}
