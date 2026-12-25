package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 主观评价页成员行：当前周期主观分与评价入口。
 */
@Data
public class EvaluationMemberVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 人员 ID */
    private String personId;

    /** 姓名 */
    private String personName;

    /** 当前周期最新主观分（该周期无评价为 null） */
    private BigDecimal score;

    /** 当前周期最新评价时间（yyyy-MM-dd HH:mm:ss） */
    private String evaluatedAt;

    /** 当前周期最新评价的评分人姓名 */
    private String evaluatorName;

    /** 当前周期最新评价备注 */
    private String remark;

    /** 本周期内被评价次数 */
    private Integer evaluationCount;

    /** 是否当前登录人本人（本人不可自评） */
    private Boolean self;

    /** 当前登录人此刻是否可对该成员提交评价 */
    private Boolean canEvaluate;

    /** 主观评价名次（按周期保存；未保存过为 null，允许并列） */
    private Integer rankNo;
}
