package com.team.capacity.capacity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 趋势单点：一个月的同一套五值。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TrendPointVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 月份，yyyy-MM */
    private String month;

    /** 当月工作日数 */
    private Integer workdayCount;

    /** 当月已排期工作量 */
    private BigDecimal workload;

    /** 当月理论产能 */
    private BigDecimal capacity;

    /** 当月缺口 */
    private BigDecimal gap;

    /** 当月缺口率（百分数），capacity=0 时为 null */
    private BigDecimal gapRatio;

    /** 1 正常 / 2 提醒 / 3 预警 */
    private Integer alertLevel;

    /** 级别文案 */
    private String alertLevelDesc;
}
