package com.team.capacity.task.dto;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.io.Serializable;
import java.util.List;

/**
 * 成员按需求项调整本人任务的工作量（Q-M02-04 结论：成员可以修改工作量）。
 *
 * <p>只改需求项的 workload（总工作量），不改需求项名称、任务日期与参与人；
 * 任务级总工作量由服务端按需求项求和刷新。多开一个字段就多一处越权面，
 * 例如放开日期等于让成员自行改排期，会直接影响产能统计口径。</p>
 */
@Data
public class TaskWorkloadUpdateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    @NotBlank(message = "任务ID不能为空")
    private String taskId;

    /** 需要调整的需求项工作量列表（每项 itemId + workload） */
    @Valid
    @NotEmpty(message = "至少需要提交一个需求项的工作量")
    private List<TaskItemWorkloadDTO> items;

    /** 乐观锁版本号，必传：并发改同一条任务时后提交的会被拒 */
    @NotNull(message = "版本号不能为空")
    private Integer version;
}
