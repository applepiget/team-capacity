package com.team.capacity.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 状态流转结果：只回变更后的状态，前端据此局部刷新状态列。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskStatusVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    private String taskId;

    /** 流转后的状态码 */
    private Integer status;

    /** 流转后的状态文案 */
    private String statusDesc;

    /** 暂停前状态，非暂停态为 null */
    private Integer prevStatus;
}
