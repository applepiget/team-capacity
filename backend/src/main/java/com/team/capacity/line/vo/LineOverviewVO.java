package com.team.capacity.line.vo;

import com.team.capacity.person.vo.PersonBriefVO;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 排名总览视图（P-01）。
 */
@Data
public class LineOverviewVO implements Serializable {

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

    /** 是否只读（历史周期 true，仅可查看排名） */
    private Boolean readonly;

    /** 年度规则与摘要 */
    private SettingVO setting;

    /** 该年度参与统计的维度列表 */
    private List<LineSummaryVO> lines = new ArrayList<>();

    /** 选中维度排名（无维度时为 null） */
    private LineRankingVO selectedLine;

    /** 当前参评成员（供评价/加减分/负责人下拉） */
    private List<PersonBriefVO> participants = new ArrayList<>();
}
