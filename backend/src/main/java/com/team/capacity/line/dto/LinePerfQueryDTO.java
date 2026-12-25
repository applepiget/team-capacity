package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 条线绩效指标与积分规则查询入参：条线 + 年度。
 */
@Data
public class LinePerfQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 条线（评价维度）ID */
    private String lineId;

    /** 年度（可空，缺省当前年） */
    private Integer year;
}
