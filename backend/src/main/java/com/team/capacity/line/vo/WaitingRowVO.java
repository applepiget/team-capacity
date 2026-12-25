package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 待评价成员（主观权重 > 0 且当前周期缺少主观名次，不参与综合排名）。
 */
@Data
public class WaitingRowVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 成员人员 ID */
    private String personId;

    /** 成员姓名 */
    private String personName;

    /** 条线积分合计（仅展示参考，带符号） */
    private BigDecimal totalScore;

    /** 条线平均名次（若可计算） */
    private BigDecimal lineAvgRank;

    /** 条线平均得分（加权分数口径展示用） */
    private BigDecimal lineAvgPoints;

    /** 是否条线负责人 */
    private Boolean lineLeader;

    /** 负责的维度名称（多个用、连接；非负责人为空串） */
    private String leaderLineNames;
}
