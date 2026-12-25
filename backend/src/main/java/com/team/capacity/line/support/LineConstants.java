package com.team.capacity.line.support;

/**
 * 条线管理常量（规则默认值与展示格式的唯一来源）。
 */
public final class LineConstants {

    /** 系统起始年度（年度参数下限） */
    public static final int MIN_YEAR = 2026;

    /** 默认主观权重 */
    public static final int DEFAULT_SUBJECTIVE_WEIGHT = 50;

    /** 默认客观权重 */
    public static final int DEFAULT_OBJECTIVE_WEIGHT = 50;

    /** 默认并列名次方式 */
    public static final String DEFAULT_TIE_MODE = "COMPETITION";

    /** 默认同分辅助排序项 */
    public static final String DEFAULT_TIE_BREAKERS = "RECENT_RECORD_TIME";

    /** 默认综合排名计算方式：加权名次 */
    public static final String DEFAULT_RANKING_MODE = "RANK";

    /** 时间展示格式 */
    public static final String TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    /** 单条证明最多图片数 */
    public static final int MAX_PROOF_FILES = 3;

    /** 单个证明图片最大字节数（5MB） */
    public static final long MAX_PROOF_FILE_SIZE = 5L * 1024L * 1024L;

    /** 文字证明最大长度 */
    public static final int MAX_PROOF_TEXT_LENGTH = 500;

    private LineConstants() {
    }
}
