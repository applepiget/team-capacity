package com.team.capacity.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 任务参与人最简视图：M-03 人员负载均分用。
 *
 * <p>只带 {@code personId} 与 {@code isOwner}：均分只需要「有几个人」和
 * 「余数给谁」，姓名由 M-03 从 {@code CapacityPersonVO} 里取，避免重复取名。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskMemberBriefVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 人员 ID */
    private String personId;

    /** 是否负责人：1 是 / 0 否（余数全给他，余数分配才有确定解） */
    private Integer isOwner;
}
