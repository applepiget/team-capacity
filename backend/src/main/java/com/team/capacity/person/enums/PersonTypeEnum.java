package com.team.capacity.person.enums;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;

/**
 * 人员类型：自有 / 外援。
 */
public enum PersonTypeEnum {

    /** 自有人员 */
    SELF(1, "自有"),

    /** 外援人员 */
    OUTSOURCE(2, "外援");

    private final Integer code;

    private final String desc;

    PersonTypeEnum(Integer code, String desc) {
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
     * @param code 类型码
     * @return 类型枚举
     */
    public static PersonTypeEnum fromValue(Integer code) {
        for (PersonTypeEnum type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        throw new BizException(ErrorCode.PARAM_INVALID, "人员类型不合法");
    }

    /**
     * 码值转文案，未知值返回空串而非抛异常，供展示兜底。
     *
     * @param code 类型码
     * @return 文案
     */
    public static String descOf(Integer code) {
        for (PersonTypeEnum type : values()) {
            if (type.code.equals(code)) {
                return type.desc;
            }
        }
        return "";
    }
}
