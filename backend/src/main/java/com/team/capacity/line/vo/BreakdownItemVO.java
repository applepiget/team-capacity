package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 综合排名积分构成项（某成员在某维度的积分）。
 */
@Data
public class BreakdownItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 维度 ID */
    private String lineId;

    /** 维度名称 */
    private String lineName;

    /** 是否已删除（历史年度保留时标注） */
    private Boolean deleted;

    /** 该维度名次（条线内排名） */
    private Integer rank;

    /** 该维度名次折算分（n − 名次 + 1，加权分数口径展示用） */
    private Integer points;

    /** 该维度积分（仅作排名依据与展示参考，带符号） */
    private BigDecimal score;

    /** 该维度积分是否包含本人加分记录 */
    private Boolean hasSelfAdd;
}
