package com.team.capacity.line.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 主观评价成员排名实体，对应 team_line_eval_rank（按年度+周期保存，允许并列名次）。
 */
@Data
@TableName("team_line_eval_rank")
public class LineEvalRankEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 排名 ID */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 统计年度 */
    private Integer statYear;

    /** 周期粒度：YEAR / QUARTER / MONTH */
    private String periodType;

    /** 期号：年度固定 0，季度 1~4，月度 1~12 */
    private Integer periodNo;

    /** 人员 ID */
    private String personId;

    /** 名次（1~参评人数，允许并列） */
    private Integer rankNo;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 更新人 */
    private String updatedBy;
}
