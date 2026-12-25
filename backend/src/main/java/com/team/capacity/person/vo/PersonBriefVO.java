package com.team.capacity.person.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 人员精简视图：供 M-02/M-03 批量取名，字段保持最小。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PersonBriefVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 人员 ID */
    private String personId;

    /** 姓名 */
    private String personName;

    /** 状态：1 在岗 / 2 离场 / 3 请假，历史任务需展示离场/请假标记 */
    private Integer status;
}
