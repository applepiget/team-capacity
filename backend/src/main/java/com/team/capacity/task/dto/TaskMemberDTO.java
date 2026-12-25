package com.team.capacity.task.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 任务参与人入参：一次提交一条参与关系。
 */
@Data
public class TaskMemberDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 人员 ID */
    @NotBlank(message = "参与人不能为空")
    private String personId;

    /** 是否负责人：1 是 / 0 否，缺省按 0 处理 */
    private Integer isOwner;

    /** 开发任务：该成员在本任务中负责的具体工作（选填，最长 500 字） */
    private String devTask;
}
