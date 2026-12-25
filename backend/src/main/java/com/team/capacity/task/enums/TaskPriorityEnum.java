package com.team.capacity.task.enums;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;

/**
 * 任务优先级：数值越小越紧急。
 */
public enum TaskPriorityEnum {

    /** 高 */
    HIGH(1, "高"),

    /** 中 */
    MEDIUM(2, "中"),

    /** 低 */
    LOW(3, "低");

    private final Integer code;

    private final String desc;

    TaskPriorityEnum(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public Integer getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 按码值解析优先级。
     *
     * @param code 优先级码
     * @return 优先级枚举
     */
    public static TaskPriorityEnum fromValue(Integer code) {
        for (TaskPriorityEnum priority : values()) {
            if (priority.code.equals(code)) {
                return priority;
            }
        }
        throw new BizException(ErrorCode.PARAM_INVALID, "优先级不合法：" + code);
    }
}
