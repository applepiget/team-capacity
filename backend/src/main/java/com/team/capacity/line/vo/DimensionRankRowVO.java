package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 维度排行榜单行。
 */
@Data
public class DimensionRankRowVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 名次 */
    private Integer rank;

    /** 成员人员 ID */
    private String personId;

    /** 成员姓名 */
    private String personName;

    /** 维度积分（带符号，2 位小数） */
    private BigDecimal score;

    /** 本维度最近一次有效加减分时间（无则 null） */
    private String recentRecordTime;

    /** 是否本维度负责人 */
    private Boolean lineLeader;
}
