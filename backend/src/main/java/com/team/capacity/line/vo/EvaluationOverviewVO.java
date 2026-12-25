package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 主观评价页总览：周期信息 + 全部参评成员当前主观分与评价入口。
 */
@Data
public class EvaluationOverviewVO implements Serializable {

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

    /** 是否只读（历史周期 true，不显示评价入口） */
    private Boolean readonly;

    /** 年度规则与摘要 */
    private SettingVO setting;

    /** 参评成员总数 */
    private Integer participantCount;

    /** 当前周期已评价人数 */
    private Integer evaluatedCount;

    /** 当前周期待评价人数 */
    private Integer pendingCount;

    /** 全部参评成员（按姓名排序） */
    private List<EvaluationMemberVO> members = new ArrayList<>();
}
