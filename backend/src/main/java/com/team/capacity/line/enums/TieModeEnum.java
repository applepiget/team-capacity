package com.team.capacity.line.enums;

/**
 * 并列名次方式：COMPETITION 占位（1,2,2,4）/ DENSE 不占位（1,2,2,3）。
 */
public enum TieModeEnum {

    /** 占位 */
    COMPETITION("占位名次（如 1、2、2、4）"),

    /** 不占位 */
    DENSE("不占位名次（如 1、2、2、3）");

    private final String desc;

    TieModeEnum(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 按编码解析（严格大小写）。
     *
     * @param code 编码
     * @return 枚举；非法返回 null
     */
    public static TieModeEnum fromCode(String code) {
        for (TieModeEnum item : values()) {
            if (item.name().equals(code)) {
                return item;
            }
        }
        return null;
    }
}
