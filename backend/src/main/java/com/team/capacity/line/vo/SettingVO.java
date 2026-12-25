package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 年度评分与排名规则视图（含公式、规则摘要与可选年度）。
 */
@Data
public class SettingVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 年度 */
    private Integer statYear;

    /** 主观权重（整数 0~100） */
    private Integer subjectiveWeight;

    /** 客观权重（整数 0~100） */
    private Integer objectiveWeight;

    /** 客观基础分 */
    private BigDecimal objectiveBaseScore;

    /** 并列名次方式编码 */
    private String tieMode;

    /** 并列名次方式文案 */
    private String tieModeDesc;

    /** 同分辅助排序项编码（有序） */
    private List<String> tieBreakers = new ArrayList<>();

    /** 同分辅助排序项文案（有序） */
    private List<String> tieBreakerDescs = new ArrayList<>();

    /** 综合排名计算方式编码：RANK / POINT */
    private String rankingMode;

    /** 综合排名计算方式文案 */
    private String rankingModeDesc;

    /** 是否只读（历史年度为 true） */
    private Boolean readonly;

    /** 贡献度公式文案 */
    private String formulaText;

    /** 维度排名规则摘要（主分数：条线积分） */
    private String dimensionRuleSummary;

    /** 综合排名规则摘要（主分数：贡献度） */
    private String comprehensiveRuleSummary;

    /** 可选年度（倒序） */
    private List<Integer> availableYears = new ArrayList<>();
}
