package com.team.capacity.config.domain;

import java.math.BigDecimal;

/**
 * 配置默认值与取值边界：全部收在此处，避免校验、懒初始化、文案三处各写一遍。
 *
 * <p>默认值与 `M-04-配置与日历-设计方案.md` §2.3 / §3.5 一致，
 * 且必须与 M-03 产能核算样例的基准（系数 1.20）对齐 ——
 * 改这里会让 M-03 的 AC 基准数字变化，属于必须同批改契约的改动。</p>
 */
public final class SettingDefaults {

    /** 单行配置的主键，固定值，任何代码不得传入其他 id */
    public static final int SINGLETON_ID = 1;

    /** 默认饱和度系数 */
    public static final BigDecimal DEFAULT_SATURATION_FACTOR = new BigDecimal("1.20");

    /** 默认「已投产移出已排期」：1 移出 */
    public static final int DEFAULT_ONLINE_EXCLUDED = 1;

    /** 默认里程碑临近天数 */
    public static final int DEFAULT_NEAR_DAYS = 7;

    /** 系数下限 */
    public static final BigDecimal MIN_SATURATION_FACTOR = new BigDecimal("0.50");

    /** 系数上限 */
    public static final BigDecimal MAX_SATURATION_FACTOR = new BigDecimal("3.00");

    /** 系数允许的最大小数位（DECIMAL(4,2) 列宽） */
    public static final int MAX_FACTOR_SCALE = 2;

    /** 临近天数下限 */
    public static final int MIN_NEAR_DAYS = 1;

    /** 临近天数上限 */
    public static final int MAX_NEAR_DAYS = 30;

    private SettingDefaults() {
    }
}
