package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 主观评价记录查询入参（按数据范围裁剪）。
 */
@Data
public class EvaluationListQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计年度（缺省当前自然年） */
    private Integer year;

    /** 周期粒度：YEAR（默认）/ QUARTER / MONTH */
    private String periodType;

    /** 期号：季度 1~4 / 月份 1~12；年度忽略 */
    private Integer periodNo;

    /** 被评人姓名（模糊） */
    private String evaluateeName;

    /** 评分人姓名（模糊） */
    private String evaluatorName;

    /** 时间范围起（yyyy-MM-dd HH:mm:ss，含） */
    private String startTime;

    /** 时间范围止（yyyy-MM-dd HH:mm:ss，含） */
    private String endTime;

    /** 页码（≥1，默认 1） */
    private Integer pageNo;

    /** 每页行数（1~100，默认 20） */
    private Integer pageSize;
}
