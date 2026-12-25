package com.team.capacity.line.enums;

/**
 * 综合排名计算方式。
 *
 * <p>RANK：加权名次，综合指数 = 主观名次 × 主观权重% + 条线平均名次 × 条线权重%，越小越靠前；</p>
 * <p>POINT：加权分数，名次折算为「n − 名次 + 1」分后加权，综合得分越大越靠前。</p>
 */
public enum LineRankingModeEnum {

    /** 加权名次（默认，保留原口径） */
    RANK("RANK", "加权名次（越小越靠前）"),

    /** 加权分数（名次折算为 n、n-1…1 分） */
    POINT("POINT", "加权分数（越大越靠前）");

    private final String code;

    private final String desc;

    LineRankingModeEnum(String code, String desc) {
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
     * 按编码取枚举，未知或空返回 null。
     *
     * @param code 编码
     * @return 枚举或 null
     */
    public static LineRankingModeEnum fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (LineRankingModeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code.trim())) {
                return item;
            }
        }
        return null;
    }
}
