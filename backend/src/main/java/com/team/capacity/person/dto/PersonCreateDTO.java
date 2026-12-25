package com.team.capacity.person.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 新增人员入参。
 */
@Data
public class PersonCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 姓名 */
    @NotBlank(message = "人员姓名不能为空")
    @Size(max = 50, message = "人员姓名不能超过50个字符")
    private String personName;

    /** 类型：1 自有 / 2 外援 */
    @NotNull(message = "人员类型不能为空")
    private Integer personType;

    /** 状态，缺省按在岗处理 */
    private Integer status;

    /** 是否计入产能，缺省按计产能处理 */
    private Integer capacityFlag;

    /** 备注 */
    @Size(max = 200, message = "备注不能超过200个字符")
    private String remark;
}
