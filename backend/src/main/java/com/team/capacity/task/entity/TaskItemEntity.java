package com.team.capacity.task.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 任务需求项实体，对应 team_task_item。
 *
 * <p>一个任务（team_task）下可以有多个需求项，每个需求项保存各自的总工作量与明细工作量；
 * 任务级工作量（workload / func / non_func / control）为各需求项对应字段的求和，由写服务同事务刷新。</p>
 */
@Data
@TableName("team_task_item")
public class TaskItemEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键，应用层雪花生成；迁移数据为 32 位定长串 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 所属任务 ID */
    private String taskId;

    /** 需求项名称 */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String itemName;

    /** 展示顺序，从 0 开始 */
    private Integer sortNo;

    /** 需求项总工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal workload;

    /** 功能工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal funcWorkload;

    /** 非功能工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal nonFuncWorkload;

    /** 管控工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal controlWorkload;

    /** 厂商功能工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal vendorFuncWorkload;

    /** 厂商非功能工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal vendorNonFuncWorkload;

    /** 分行功能工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal branchFuncWorkload;

    /** 分行非功能工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal branchNonFuncWorkload;

    /** 功能点数 */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal functionPoint;

    /** 功能测试工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal funcTestWorkload;

    /** 非功能测试工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal nonFuncTestWorkload;

    /** 性能测试工作量（人天） */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal perfTestWorkload;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 创建人 */
    private String createdBy;

    /** 更新人 */
    private String updatedBy;

    /** 逻辑删除标记：0 正常 / 1 已删除 */
    @TableLogic(value = "0", delval = "1")
    private Integer isDeleted;
}
