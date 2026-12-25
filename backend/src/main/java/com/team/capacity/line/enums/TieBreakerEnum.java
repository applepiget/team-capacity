package com.team.capacity.line.enums;

/**
 * 同分辅助排序项（有序，0~2 项）。
 */
public enum TieBreakerEnum {

    /** 最近一次有效加减分时间（较近者排前，无记录者排后） */
    RECENT_RECORD_TIME("最近一次有效加减分时间（较近优先）"),

    /** 主观评价更优优先：条线排名按当前主观分较高优先，综合排名按主观名次更靠前优先 */
    SUBJECTIVE_SCORE("主观评价更优优先（名次更靠前 / 评分更高）");

    private final String desc;

    TieBreakerEnum(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 按编码解析。
     *
     * @param code 编码
     * @return 枚举；非法返回 null
     */
    public static TieBreakerEnum fromCode(String code) {
        for (TieBreakerEnum item : values()) {
            if (item.name().equals(code)) {
                return item;
            }
        }
        return null;
    }
}
