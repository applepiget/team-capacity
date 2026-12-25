package com.team.capacity.capacity.enums;

/**
 * 产能预警级别。码值对外输出，前端按码取颜色与文案。
 */
public enum AlertLevelEnum {

    /** 正常：未超出理论产能 */
    NORMAL(1, "正常"),

    /** 提醒：超出但不超过阈值 */
    WARN(2, "提醒"),

    /** 预警：超出超过阈值，或「无产能却有活」 */
    DANGER(3, "预警");

    private final int code;

    private final String desc;

    AlertLevelEnum(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 码值转文案，未知值返回空串而非抛异常，供展示兜底。
     *
     * @param code 级别码
     * @return 文案
     */
    public static String descOf(Integer code) {
        for (AlertLevelEnum level : values()) {
            if (Integer.valueOf(level.code).equals(code)) {
                return level.desc;
            }
        }
        return "";
    }
}
