package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 维度摘要（总览左侧列表 + 条线维护列表）。
 */
@Data
public class LineSummaryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 维度 ID */
    private String lineId;

    /** 维度名称 */
    private String lineName;

    /** 是否为已删除维度（仅历史年度保留时出现） */
    private Boolean deleted;

    /** 负责人人员 ID（可空） */
    private String leaderPersonId;

    /** 负责人姓名（可空） */
    private String leaderName;

    /** 负责人状态：OK 正常 / UNASSIGNED 待分配 / UNAVAILABLE 不可用 */
    private String leaderState;

    /** 负责人状态文案 */
    private String leaderStateText;

    /** 说明 */
    private String description;

    /** 参评成员数 */
    private Integer participantCount;

    /** 维度积分合计 */
    private BigDecimal totalScore;

    /** 排序号 */
    private Integer sortNo;

    /** 创建时间（yyyy-MM-dd HH:mm:ss） */
    private String createdAt;
}
