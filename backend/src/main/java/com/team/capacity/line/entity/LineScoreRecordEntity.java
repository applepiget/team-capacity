package com.team.capacity.line.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 条线加减分记录实体，对应 team_line_score_record（只增；仅当前年度有效记录可逻辑撤销）。
 */
@Data
@TableName("team_line_score_record")
public class LineScoreRecordEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 记录 ID */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 统计年度（服务端生成） */
    private Integer statYear;

    /** 维度 ID */
    private String lineId;

    /** 被加减分成员人员 ID */
    private String memberPersonId;

    /** 方向：1 加分 / 2 减分 */
    private Integer direction;

    /** 分值幅度（0.01~20.00） */
    private BigDecimal amount;

    /** 带符号分值（加正减负） */
    private BigDecimal signedScore;

    /** 原因 */
    private String reason;

    /** 文字证明（选填） */
    private String proofText;

    /** 是否本人加分：1 是 / 0 否 */
    private Integer selfAdd;

    /** 操作人人员 ID（无绑定人员的管理员/团队负责人存登录账号） */
    private String operatorPersonId;

    /** 发生时间（服务端） */
    private LocalDateTime occurredAt;

    /** 状态：1 有效 / 2 已撤销 */
    private Integer status;

    /** 撤销人登录账号 ID */
    private String revokedBy;

    /** 撤销时间 */
    private LocalDateTime revokedAt;

    /** 撤销原因 */
    private String revokedReason;

    /** 幂等请求号 */
    private String requestId;

    /** 写入时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;
}
