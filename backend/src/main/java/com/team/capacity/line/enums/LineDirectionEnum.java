package com.team.capacity.line.enums;

/**
 * 加减分方向：1 加分 / 2 减分。
 */
public enum LineDirectionEnum {

    /** 加分 */
    ADD(1, "加分"),

    /** 减分 */
    DEDUCT(2, "减分");

    private final Integer code;

    private final String desc;

    LineDirectionEnum(Integer code, String desc) {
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
     * 按码值解析。
     *
     * @param code 方向码
     * @return 方向枚举
     */
    public static LineDirectionEnum fromValue(Integer code) {
        for (LineDirectionEnum item : values()) {
            if (item.code.equals(code)) {
                return item;
            }
        }
        return null;
    }

    /**
     * 码值转文案。
     *
     * @param code 方向码
     * @return 文案；未知返回空串
     */
    public static String descOf(Integer code) {
        LineDirectionEnum item = fromValue(code);
        return item == null ? "" : item.desc;
    }
}
