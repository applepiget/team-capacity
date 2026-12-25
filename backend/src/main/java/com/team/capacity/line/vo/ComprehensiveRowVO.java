package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 综合排名行（主观评价名次与条线平均名次加权合成的综合指数）。
 */
@Data
public class ComprehensiveRowVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 综合名次（综合指数升序，越小越靠前） */
    private Integer rank;

    /** 成员人员 ID */
    private String personId;

    /** 成员姓名 */
    private String personName;

    /** 主观名次（取自主观评价拖拽排名；无排名时按主观分排序兜底） */
    private Integer subjectiveRank;

    /** 主观得分 = 参评人数 − 主观名次 + 1（加权分数口径展示用） */
    private BigDecimal subjectivePoints;

    /** 条线平均名次（全部有效条线名次的算术平均，2 位小数） */
    private BigDecimal lineAvgRank;

    /** 条线平均得分（各有效条线折算分的算术平均，2 位小数） */
    private BigDecimal lineAvgPoints;

    /** 综合指数 = 主观名次 × 主观权重% + 条线平均名次 × 条线名次权重%（加权名次口径，越小越靠前） */
    private BigDecimal compositeIndex;

    /** 综合得分 = 主观得分 × 主观权重% + 条线平均得分 × 条线名次权重%（加权分数口径，越大越靠前） */
    private BigDecimal compositePoints;

    /** 各条线名次明细（含条线名次与该条线积分参考值） */
    private List<BreakdownItemVO> breakdown = new ArrayList<>();

    /** 是否条线负责人 */
    private Boolean lineLeader;

    /** 负责的维度名称（多个用、连接；非负责人为空串） */
    private String leaderLineNames;
}
