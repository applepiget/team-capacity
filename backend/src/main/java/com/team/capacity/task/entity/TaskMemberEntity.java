package com.team.capacity.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 任务-参与人关系实体，对应 team_task_member。
 *
 * <p>聚合内实体：只随任务一起增删，没有独立生命周期，也没有更新语义
 * （改负责人 = 更新 is_owner 标记，而不是删了重插，以保持关系行 ID 稳定）。</p>
 */
@Data
@TableName("team_task_member")
public class TaskMemberEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键，应用层雪花生成 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 任务 ID */
    private String taskId;

    /** 人员 ID */
    private String personId;

    /** 是否负责人：1 是 / 0 否，同一任务恰好一个 1（由应用层保证） */
    private Integer isOwner;

    /** 开发任务：该成员在本任务中负责的具体工作，允许为空 */
    private String devTask;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 创建人 */
    private String createdBy;
}
