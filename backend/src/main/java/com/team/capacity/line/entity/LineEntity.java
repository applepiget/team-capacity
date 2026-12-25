package com.team.capacity.line.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 条线（评价维度）实体，对应 team_line。
 *
 * <p>逻辑删除：is_deleted=1 且 active_name 置 NULL（释放名称唯一约束）。</p>
 */
@Data
@TableName("team_line")
public class LineEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 维度 ID */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 维度名称 */
    private String lineName;

    /** 未删除时的名称（唯一约束）；删除后为 NULL */
    private String activeName;

    /** 负责人人员 ID（可空=待分配） */
    private String leaderPersonId;

    /** 维度说明 */
    private String description;

    /** 是否逻辑删除：1 是 / 0 否 */
    private Integer isDeleted;

    /** 删除时间（决定删除年度） */
    private LocalDateTime deletedAt;

    /** 排序号 */
    private Integer sortNo;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 创建人 */
    private String createdBy;

    /** 更新人 */
    private String updatedBy;
}
