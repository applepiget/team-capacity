package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 条线绩效指标与积分规则视图（按条线 + 年度，仅作展示与人工加减分参考）。
 */
@Data
public class LinePerfVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 条线 ID */
    private String lineId;

    /** 年度 */
    private Integer statYear;

    /** 是否只读（历史年度为 true） */
    private Boolean readonly;

    /** 绩效指标（按录入顺序） */
    private List<LinePerfIndicatorVO> indicators = new ArrayList<>();

    /** 积分规则（按录入顺序） */
    private List<LinePerfRuleVO> rules = new ArrayList<>();
}
