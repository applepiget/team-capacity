package com.team.capacity.line.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 条线积分规则实体，对应 team_line_score_rule（按年度配置，仅作展示与人工加减分参考）。
 */
@Data
@TableName("team_line_score_rule")
public class LineScoreRuleEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 积分规则 ID */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 条线（评价维度）ID */
    private String lineId;

    /** 统计年度 */
    private Integer statYear;

    /** 积分规则名称 */
    private String ruleName;

    /** 积分规则说明（分值 / 触发条件） */
    private String ruleDesc;

    /** 排序号 */
    private Integer sortNo;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 创建人 */
    private String createdBy;

    /** 更新人 */
    private String updatedBy;
}
