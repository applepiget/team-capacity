package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 保存年度评分与排名规则入参（仅当前年度、仅系统管理员）。
 */
@Data
public class SettingSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 年度（缺省当前年度；非当前年度拒绝） */
    private Integer year;

    /** 主观评价权重（0~100 整数） */
    private Integer subjectiveWeight;

    /** 客观加减分权重（0~100 整数） */
    private Integer objectiveWeight;

    /** 客观基础分（0.00~100.00，最多 2 位小数） */
    private BigDecimal objectiveBaseScore;

    /** 并列名次方式：COMPETITION / DENSE */
    private String tieMode;

    /** 同分辅助排序项（0~2 项、不重复） */
    private List<String> tieBreakers;

    /** 综合排名计算方式：RANK 加权名次 / POINT 加权分数（缺省 RANK） */
    private String rankingMode;
}
