package com.team.capacity.line.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 加减分记录视图（记录中心）。
 */
@Data
public class ScoreRecordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 记录 ID */
    private String id;

    /** 统计年度 */
    private Integer statYear;

    /** 维度 ID */
    private String lineId;

    /** 维度名称 */
    private String lineName;

    /** 维度是否已删除 */
    private Boolean lineDeleted;

    /** 成员人员 ID */
    private String memberPersonId;

    /** 成员姓名 */
    private String memberName;

    /** 方向：1 加分 / 2 减分 */
    private Integer direction;

    /** 方向文案 */
    private String directionDesc;

    /** 分值幅度（正数） */
    private BigDecimal amount;

    /** 带符号分值 */
    private BigDecimal signedScore;

    /** 原因 */
    private String reason;

    /** 文字证明（选填） */
    private String proofText;

    /** 是否本人加分 */
    private Boolean selfAdd;

    /** 操作人人员 ID */
    private String operatorPersonId;

    /** 操作人姓名 */
    private String operatorName;

    /** 发生时间（yyyy-MM-dd HH:mm:ss） */
    private String occurredAt;

    /** 状态：1 有效 / 2 已撤销 */
    private Integer status;

    /** 状态文案 */
    private String statusDesc;

    /** 撤销人账号 ID */
    private String revokedBy;

    /** 撤销人姓名/账号（展示用） */
    private String revokedByName;

    /** 撤销时间 */
    private String revokedAt;

    /** 撤销原因 */
    private String revokedReason;

    /** 证明图片 */
    private List<ProofFileVO> proofFiles = new ArrayList<>();

    /** 当前登录人是否可撤销（当前年度 + 有效 + 维度有效 + 管理员或本维度合格负责人） */
    private Boolean revocable;
}
