package com.team.capacity.task.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.List;

/**
 * 批量编辑任务入参：只修改传入的字段，未传字段保持不变。
 *
 * <p>不含状态与任务编号：状态只能经状态机流转，任务编号创建后不可修改。</p>
 */
@Data
public class TaskBatchUpdateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 目标任务 ID 集合 */
    @NotEmpty(message = "请选择要编辑的任务")
    @Size(max = 200, message = "单次最多批量编辑200条任务")
    private List<String> taskIds;

    /** 优先级：1 高 / 2 中 / 3 低；不传不修改 */
    private Integer priority;

    /** 任务分类；不传不修改，传空白表示清空 */
    @Size(max = 32, message = "任务分类不能超过32个字符")
    private String taskCategory;

    /** 任务类型；不传不修改，传空白表示清空 */
    @Size(max = 32, message = "任务类型不能超过32个字符")
    private String taskType;

    /** 牵头部门；不传不修改，传空白表示清空 */
    @Size(max = 100, message = "牵头部门不能超过100个字符")
    private String leadDeptName;

    /** 牵头产品；不传不修改，传空白表示清空 */
    @Size(max = 100, message = "牵头产品不能超过100个字符")
    private String leadProductName;

    /** 拟定批次；不传不修改，传空白表示清空 */
    @Size(max = 50, message = "拟定批次不能超过50个字符")
    private String plannedBatch;

    /** 实施部门名称；不传不修改，传空白表示清空 */
    @Size(max = 100, message = "实施部门名称不能超过100个字符")
    private String implDeptName;

    /** 实施团队名称；不传不修改，传空白表示清空 */
    @Size(max = 100, message = "实施团队名称不能超过100个字符")
    private String implTeamName;
}
