package com.team.capacity.line.enums;

/**
 * 条线统计周期粒度：年度 / 季度 / 月度。
 */
public enum LinePeriodTypeEnum {

    /** 年度 */
    YEAR("YEAR", "年度"),

    /** 季度 */
    QUARTER("QUARTER", "季度"),

    /** 月度 */
    MONTH("MONTH", "月度");

    private final String code;

    private final String desc;

    LinePeriodTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 按编码解析（忽略大小写与首尾空白）。
     *
     * @param code 编码
     * @return 枚举；非法返回 null
     */
    public static LinePeriodTypeEnum fromCode(String code) {
        if (code == null) {
            return null;
        }
        String value = code.trim();
        for (LinePeriodTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(value)) {
                return item;
            }
        }
        return null;
    }
}
