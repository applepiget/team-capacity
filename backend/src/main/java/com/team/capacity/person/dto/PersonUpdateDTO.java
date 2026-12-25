package com.team.capacity.person.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 编辑人员入参：整体覆盖语义，可编辑字段必须全量提交。
 */
@Data
public class PersonUpdateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 目标人员 ID */
    @NotBlank(message = "人员ID不能为空")
    private String personId;

    /** 姓名 */
    @NotBlank(message = "人员姓名不能为空")
    @Size(max = 50, message = "人员姓名不能超过50个字符")
    private String personName;

    /** 类型：1 自有 / 2 外援 */
    @NotNull(message = "人员类型不能为空")
    private Integer personType;

    /** 状态：1 在岗 / 2 离场 / 3 请假 */
    @NotNull(message = "人员状态不能为空")
    private Integer status;

    /** 是否计入产能：1 是 / 0 否 */
    @NotNull(message = "计产能标记不能为空")
    private Integer capacityFlag;

    /** 备注，不传视为清空 */
    @Size(max = 200, message = "备注不能超过200个字符")
    private String remark;
}
