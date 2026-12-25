package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 主观评价记录视图。
 */
@Data
public class EvaluationVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 评价 ID */
    private String id;

    /** 统计年度 */
    private Integer statYear;

    /** 评分人人员 ID（管理员未绑定人员时为空） */
    private String evaluatorPersonId;

    /** 评分人姓名（管理员无绑定人员时显示「系统管理员」） */
    private String evaluatorName;

    /** 被评人人员 ID */
    private String evaluateePersonId;

    /** 被评人姓名 */
    private String evaluateeName;

    /** 分数 */
    private BigDecimal score;

    /** 备注（空为 null） */
    private String remark;

    /** 评价时间（yyyy-MM-dd HH:mm:ss） */
    private String evaluatedAt;
}
