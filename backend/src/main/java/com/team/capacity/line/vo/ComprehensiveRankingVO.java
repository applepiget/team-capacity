package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 综合排名视图（P-02）。
 */
@Data
public class ComprehensiveRankingVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计年度 */
    private Integer year;

    /** 周期粒度：YEAR / QUARTER / MONTH */
    private String periodType;

    /** 期号（年度为 null） */
    private Integer periodNo;

    /** 周期展示文案（如 2026年12月 / 2026年第4季度 / 2026年度） */
    private String periodLabel;

    /** 当前自然年 */
    private Integer currentYear;

    /** 综合排名计算方式：RANK 加权名次 / POINT 加权分数 */
    private String rankingMode;

    /** 是否只读（历史周期 true） */
    private Boolean readonly;

    /** 年度配置与摘要（规则按年度生效，周期仅决定统计范围） */
    private SettingVO setting;

    /** 贡献度公式文案 */
    private String formulaText;

    /** 排名规则摘要 */
    private String ruleSummary;

    /** 综合排名（按贡献度降序） */
    private List<ComprehensiveRowVO> rows = new ArrayList<>();

    /** 待评价成员（不参与综合排名） */
    private List<WaitingRowVO> waiting = new ArrayList<>();
}
