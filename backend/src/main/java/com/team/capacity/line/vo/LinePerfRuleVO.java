package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 条线积分规则视图。
 */
@Data
public class LinePerfRuleVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 规则名称 */
    private String ruleName;

    /** 规则说明（分值 / 触发条件） */
    private String ruleDesc;
}
