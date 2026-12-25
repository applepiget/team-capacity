package com.team.capacity.person.enums;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;

/**
 * 是否标记：0 否 / 1 是，用于计产能开关。
 */
public enum FlagEnum {

    /** 否 */
    NO(0),

    /** 是 */
    YES(1);

    private final Integer code;

    FlagEnum(Integer code) {
        this.code = code;
    }

    public Integer getCode() {
        return code;
    }

    /**
     * 按码值解析，非法值抛 1001。
     *
     * @param code 标记码
     * @return 标记枚举
     */
    public static FlagEnum fromValue(Integer code) {
        for (FlagEnum flag : values()) {
            if (flag.code.equals(code)) {
                return flag;
            }
        }
        throw new BizException(ErrorCode.PARAM_INVALID, "计产能标记不合法");
    }
}
