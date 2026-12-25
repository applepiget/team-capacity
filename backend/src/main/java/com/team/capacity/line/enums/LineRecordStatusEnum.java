package com.team.capacity.line.enums;

/**
 * 加减分记录状态：1 有效 / 2 已撤销。
 */
public enum LineRecordStatusEnum {

    /** 有效 */
    VALID(1, "有效"),

    /** 已撤销 */
    REVOKED(2, "已撤销");

    private final Integer code;

    private final String desc;

    LineRecordStatusEnum(Integer code, String desc) {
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
     * 码值转文案。
     *
     * @param code 状态码
     * @return 文案；未知返回空串
     */
    public static String descOf(Integer code) {
        for (LineRecordStatusEnum item : values()) {
            if (item.code.equals(code)) {
                return item.desc;
            }
        }
        return "";
    }
}
