package com.team.capacity.line.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 条线主观评价记录实体，对应 team_line_evaluation（只增不改不删）。
 */
@Data
@TableName("team_line_evaluation")
public class LineEvaluationEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 评价 ID */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 统计年度（服务端生成） */
    private Integer statYear;

    /** 评分人人员 ID（团队负责人；系统管理员未绑定人员时为空） */
    private String evaluatorPersonId;

    /** 被评人人员 ID */
    private String evaluateePersonId;

    /** 主观评分（0.00~100.00） */
    private BigDecimal score;

    /** 备注 */
    private String remark;

    /** 评价时间 */
    private LocalDateTime evaluatedAt;

    /** 幂等请求号 */
    private String requestId;

    /** 写入时间 */
    private LocalDateTime createdAt;
}
