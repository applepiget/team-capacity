package com.team.capacity.line.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 条线绩效指标实体，对应 team_line_indicator（按年度配置，仅作展示与人工加减分参考）。
 */
@Data
@TableName("team_line_indicator")
public class LineIndicatorEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 绩效指标 ID */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 条线（评价维度）ID */
    private String lineId;

    /** 统计年度 */
    private Integer statYear;

    /** 绩效指标名称 */
    private String indicatorName;

    /** 目标值 / 衡量标准（展示文本，可空） */
    private String targetText;

    /** 考核口径说明（可空） */
    private String description;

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
