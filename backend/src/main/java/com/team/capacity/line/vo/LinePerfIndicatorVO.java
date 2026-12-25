package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 条线绩效指标视图。
 */
@Data
public class LinePerfIndicatorVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 指标名称 */
    private String indicatorName;

    /** 目标值 / 衡量标准 */
    private String targetText;

    /** 考核口径说明 */
    private String description;
}
