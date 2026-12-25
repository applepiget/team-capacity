package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 维度排名详情（总览右侧）。
 */
@Data
public class LineRankingVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 维度 ID */
    private String lineId;

    /** 维度名称 */
    private String lineName;

    /** 是否已删除（历史年度保留时标注） */
    private Boolean deleted;

    /** 负责人人员 ID */
    private String leaderPersonId;

    /** 负责人姓名 */
    private String leaderName;

    /** 负责人状态：OK / UNASSIGNED / UNAVAILABLE */
    private String leaderState;

    /** 负责人状态文案 */
    private String leaderStateText;

    /** 说明 */
    private String description;

    /** 参评成员数 */
    private Integer participantCount;

    /** 维度积分合计（等于榜单全部成员积分之和） */
    private BigDecimal totalScore;

    /** 当前登录人是否可对本维度加减分（管理员/团队负责人任意有效条线，或合格条线负责人；仅当前年度） */
    private Boolean canScore;

    /** 排行榜（全部参评成员，含 0 分与负分） */
    private List<DimensionRankRowVO> rows = new ArrayList<>();

    /** 本条线该年度的绩效指标与积分规则（全员可见，未配置时为空列表） */
    private LinePerfVO perf;
}
