package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 维度总览入参：年度 / 周期粒度 / 期号 + 可选选中维度。
 */
@Data
public class LineOverviewQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计年度（缺省当前自然年） */
    private Integer year;

    /** 周期粒度：YEAR（默认）/ QUARTER / MONTH */
    private String periodType;

    /** 期号：季度 1~4 / 月份 1~12；年度忽略 */
    private Integer periodNo;

    /** 选中维度 ID（可空；缺省取第一个参与统计的维度） */
    private String lineId;
}
