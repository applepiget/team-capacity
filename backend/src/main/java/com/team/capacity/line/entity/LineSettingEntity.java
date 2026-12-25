package com.team.capacity.line.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 条线年度评分配置实体，对应 team_line_setting（每年 1 行）。
 */
@Data
@TableName("team_line_setting")
public class LineSettingEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 统计年度 */
    private Integer statYear;

    /** 主观评价权重（0~100 整数） */
    private Integer subjectiveWeight;

    /** 客观加减分权重（0~100 整数） */
    private Integer objectiveWeight;

    /** 客观基础分 */
    private BigDecimal objectiveBaseScore;

    /** 并列名次方式：COMPETITION / DENSE */
    private String tieMode;

    /** 同分辅助排序项（逗号分隔、有序） */
    private String tieBreakers;

    /** 综合排名计算方式：RANK 加权名次 / POINT 加权分数 */
    private String rankingMode;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 更新人 */
    private String updatedBy;
}
