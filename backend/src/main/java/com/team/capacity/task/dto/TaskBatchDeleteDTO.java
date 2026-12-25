package com.team.capacity.task.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.List;

/**
 * 批量删除任务入参。
 */
@Data
public class TaskBatchDeleteDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 目标任务 ID 集合 */
    @NotEmpty(message = "请选择要删除的任务")
    @Size(max = 200, message = "单次最多批量删除200条任务")
    private List<String> taskIds;
}
