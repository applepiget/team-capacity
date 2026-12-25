package com.team.capacity.capacity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 区间产能对比与预警视图（API-13）。
 *
 * <p>{@code includedStatus} 与 {@code saturationFactor} / {@code onlineExcluded} 一起原样回传，
 * 是为了让页面脚注能说清「这次是按什么口径算的」—— 系统管理员看到 132.0 时必须能自己复核
 * 「5 人 × 22 天 × 1.20」，否则数字无从解释。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CapacitySummaryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 区间开始 */
    private String startDate;

    /** 区间结束 */
    private String endDate;

    /** 区间自然日数 */
    private Integer dayCount;

    /** 区间工作日数 */
    private Integer workdayCount;

    /** 计产能人数 P */
    private Integer capacityPersonCount;

    /** 本次核算用的饱和度系数 */
    private BigDecimal saturationFactor;

    /** 本次核算用的「已投产移出」开关 */
    private Integer onlineExcluded;

    /** 本次实际计入的状态码集合 */
    private List<Integer> includedStatus;

    /** 计入核算的任务数 */
    private Integer taskCount;

    /** 已排期工作量 */
    private BigDecimal workload;

    /** 理论产能 */
    private BigDecimal capacity;

    /** 缺口 */
    private BigDecimal gap;

    /** 缺口率（百分数），capacity=0 时为 null */
    private BigDecimal gapRatio;

    /** 1 正常 / 2 提醒 / 3 预警 */
    private Integer alertLevel;

    /** 级别文案 */
    private String alertLevelDesc;

    /** 明细 */
    private List<CapacityTaskVO> breakdown;
}
