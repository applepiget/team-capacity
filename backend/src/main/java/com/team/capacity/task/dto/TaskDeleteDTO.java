package com.team.capacity.task.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 删除任务入参。
 */
@Data
public class TaskDeleteDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    @NotBlank(message = "任务ID不能为空")
    private String taskId;
}
