package com.team.capacity.person.enums;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;

/**
 * 人员状态：在岗 / 离场 / 请假。离场与请假人员不计入在岗口径（产能、登录、任务参与人、条线参评），但保留历史任务关联。
 */
public enum PersonStatusEnum {

    /** 在岗 */
    ON_DUTY(1, "在岗"),

    /** 离场 */
    DEPARTED(2, "离场"),

    /** 请假（M-08：全系统按非在岗口径处理，返岗改回在岗后恢复） */
    LEAVE(3, "请假");

    private final Integer code;

    private final String desc;

    PersonStatusEnum(Integer code, String desc) {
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
     * 按码值解析，非法值抛 1001。
     *
     * @param code 状态码
     * @return 状态枚举
     */
    public static PersonStatusEnum fromValue(Integer code) {
        for (PersonStatusEnum status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        throw new BizException(ErrorCode.PARAM_INVALID, "人员状态不合法");
    }

    /**
     * 码值转文案，未知值返回空串，供展示兜底。
     *
     * @param code 状态码
     * @return 文案
     */
    public static String descOf(Integer code) {
        for (PersonStatusEnum status : values()) {
            if (status.code.equals(code)) {
                return status.desc;
            }
        }
        return "";
    }
}
