package com.team.capacity.line.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 条线绩效指标与积分规则保存入参（仅当前年度、仅系统管理员）。
 */
@Data
public class LinePerfSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 条线（评价维度）ID */
    @NotBlank(message = "请选择条线")
    private String lineId;

    /** 年度（可空，缺省当前年；仅可保存当前年度） */
    private Integer year;

    /** 绩效指标（最多 10 条，可空表示清空） */
    private List<IndicatorItem> indicators = new ArrayList<>();

    /** 积分规则（最多 10 条，可空表示清空） */
    private List<RuleItem> rules = new ArrayList<>();

    /** 绩效指标条目 */
    @Data
    public static class IndicatorItem implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 指标名称（必填，1–30 字符） */
        private String indicatorName;

        /** 目标值 / 衡量标准（选填，≤50 字符） */
        private String targetText;

        /** 考核口径说明（选填，≤200 字符） */
        private String description;
    }

    /** 积分规则条目 */
    @Data
    public static class RuleItem implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 规则名称（必填，1–30 字符） */
        private String ruleName;

        /** 规则说明：分值 / 触发条件（必填，1–200 字符） */
        private String ruleDesc;
    }
}
