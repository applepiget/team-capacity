package com.team.capacity.capacity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 人员负载单行（API-15）。
 *
 * <p>{@code loadRatio} 是<b>占比</b>（负载 ÷ 个人产能），不是缺口率；团队侧叫 {@code gapRatio}。
 * 两个字段名刻意不同，防止前端把两个百分比当成同一件事（189.4% 的占比绝不能被读成「缺口率 89.4%，正常」）。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PersonLoadItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 人员 ID */
    private String personId;

    /** 姓名 */
    private String personName;

    /** 类型码 */
    private Integer personType;

    /** 类型文案 */
    private String personTypeDesc;

    /** 该人参与的任务数 */
    private Integer taskCount;

    /** 分摊负载 */
    private BigDecimal workload;

    /** 个人理论产能 = 1 × W × factor */
    private BigDecimal capacity;

    /** 个人缺口 = workload − capacity */
    private BigDecimal gap;

    /** 占个人产能比例（百分数）；capacity=0 时为 null */
    private BigDecimal loadRatio;

    /** 1 正常 / 2 提醒 / 3 预警 */
    private Integer alertLevel;

    /** 级别文案 */
    private String alertLevelDesc;
}
