package com.team.capacity.task.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 状态流转入参。
 */
@Data
public class TaskStatusChangeDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    @NotBlank(message = "任务ID不能为空")
    private String taskId;

    /** 流转事件，取值见 TaskEventEnum */
    @NotBlank(message = "流转事件不能为空")
    private String event;

    /** 原因，暂停/取消/回退时写日志用 */
    @Size(max = 200, message = "原因不能超过200个字符")
    private String reason;
}
