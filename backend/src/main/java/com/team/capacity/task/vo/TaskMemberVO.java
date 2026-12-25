package com.team.capacity.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 任务参与人视图：姓名与在岗状态由后端补齐，前端不再二次取数。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskMemberVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 人员 ID */
    private String personId;

    /** 姓名，人员已被删除时为「未知人员」 */
    private String personName;

    /** 是否负责人：1 是 / 0 否 */
    private Integer isOwner;

    /** 开发任务：该成员在本任务中负责的具体工作 */
    private String devTask;

    /** 在岗状态文案，离场人员仍保留在历史任务里 */
    private String statusDesc;
}
