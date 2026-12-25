package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 主观评价成员总览入参：年度 / 周期粒度 / 期号。
 */
@Data
public class EvaluationOverviewQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计年度（缺省当前自然年） */
    private Integer year;

    /** 周期粒度：YEAR（默认）/ QUARTER / MONTH */
    private String periodType;

    /** 期号：季度 1~4 / 月份 1~12；年度忽略 */
    private Integer periodNo;
}
